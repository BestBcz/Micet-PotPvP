"""Load the migrated stack on an isolated loopback R3 server and examine translated packets."""
import argparse
from contextlib import contextmanager
import io
import json
import shutil
import tempfile
import threading
import os
from pathlib import Path
import struct
import subprocess
import sys
import time
import zipfile

HERE = Path(__file__).resolve().parent
MP = HERE.parent
parser = argparse.ArgumentParser()
parser.add_argument('--core', type=Path, required=True)
parser.add_argument('--plugins', type=Path, default=MP.parent)
parser.add_argument('--dependencies', type=Path, default=HERE/'stores/target/dependency')
parser.add_argument('--bridge', type=Path, help='Optional MicetSiteBridge JAR. External sync stays disabled.')
parser.add_argument('--lunar', action='store_true')
parser.add_argument('--velocity', type=Path)
parser.add_argument('--practice', action='store_true', help='Include practice rounds and a reconnect')
parser.add_argument('--holograms', action='store_true', help='Check old text, boards and live match labels without HD')
parser.add_argument('--bot', type=Path, help='Optional MineralBot Velocity all.jar for live practice checks')
parser.add_argument('--proxy-java', type=Path, default=Path(os.environ['JAVA_HOME'])/'bin/java')
parser.add_argument('--eula-agreed', action='store_true', required=True)
args = parser.parse_args()
if args.bot:
    args.practice = True
if args.bot and (not args.velocity or not args.bot.is_file()):
    parser.error('--bot requires an existing all.jar and --velocity')
sys.path.insert(0, str(args.core.resolve()/'tools/r3'))
from disguise_test import Viewer
from smoke import JAR, ROOT, backend, run_proxy, text, string, number, varint, validate_jar
from packet_stack import PROVIDER, TARGET, LITE, verify

AQUA = args.plugins/'AquaCore/release/AquaCore.jar'
PLUGIN = MP/'target/MicetPvP-4.0.jar'


@contextmanager
def stores():
    java = Path(os.environ['JAVA_HOME'])/'bin/java'
    proc = subprocess.Popen([java, '-XX:ActiveProcessorCount=4', '-cp', str(args.dependencies/'*'),
                             HERE/'stores/TestStores.java'], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    try:
        answer = proc.stdout.readline().split()
        if len(answer) != 5 or answer[0] != b'PORTS':
            raise RuntimeError('Failed to start the three isolated stores')
        ports = list(map(int, answer[1:]))
        if len(set(ports)) != 4 or min(ports) <= 0:
            raise RuntimeError('Invalid ephemeral ports')
        yield ports
    finally:
        try:
            proc.communicate(timeout=12)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()
            raise
    assert proc.returncode == 0


def configure(plugins, ports):
    if args.bridge:
        folder = plugins/'MicetSiteBridge'
        folder.mkdir()
        (folder/'config.yml').write_text('enabled: false\n', encoding='utf-8')
    if args.practice or args.holograms:
        prepare_practice(plugins)
    (plugins.parent/'forwarding.secret').write_text(os.urandom(32).hex(), encoding='ascii')
    if args.lunar:
        lunar = plugins/'LunarClientAPI'
        lunar.mkdir()
        (lunar/'config.yml').write_text('kick-player:\n  enabled: false\n', encoding='utf-8')
    folder = plugins/'MicetPvP'
    folder.mkdir()
    (folder/'config.yml').write_text(
        'ServerName: lobby\n'
        'Modes:\n  EmeraldRush:\n    StartingLives: 2\n'
        f'Mongo:\n  Host: 127.0.0.1\n  Port: {ports[0]}\n  Auth:\n    Enabled: false\n'
        f'LocalRedis:\n  Host: 127.0.0.1\n  Port: {ports[1]}\n'
        f'BackboneRedis:\n  Host: 127.0.0.1\n  Port: {ports[2]}\n', encoding='utf-8')
    if args.holograms:
        # Fixed flat-world spawn from smoke.backend. The real plugin and its old patch are absent.
        legacy = plugins/'HolographicDisplays'
        legacy.mkdir()
        (legacy/'database.yml').write_text(
            "board:\n  location: world, -303.5, 8.0, 1473.5\n  lines: ['&b旧大厅', '', '&aLegacyBottom']\n",
            encoding='utf8')
        with (folder/'config.yml').open('a', encoding='utf8') as config:
            config.write("LeaderboardHolograms:\n  Enabled: true\n  Boards:\n"
                         "    TestGlobal: {Type: GLOBAL, World: world, X: -306.5, Y: 8, Z: 1473.5, Title: '&bGlobalProbe'}\n")
    folder = plugins/'AquaCore'
    folder.mkdir()
    (folder/'database.yml').write_text(
        f'DATABASE-TYPE: FLAT_FILE\nREDIS:\n  ENABLED: true\n  HOST: 127.0.0.1\n  PORT: {ports[3]}\n  PASSWORD: ""\n')
    (folder/'discord.yml').write_text('discord_web_hook:\n  enabled: false\n')
    with zipfile.ZipFile(AQUA) as jar:
        config = jar.read('settings.yml').decode('utf-8').replace('\r\n', '\n')
    for option in ('media:\n  load-icons', 'name-mc:\n  enabled', 'receive-updates-notifications', 'server-monitor'):
        if option + ': true' not in config:
            raise ValueError('Check settings before running: ' + option)
        config = config.replace(option + ': true', option + ': false')
    (folder/'settings.yml').write_text(config, encoding='utf-8')
    folder = plugins/'qLib'
    folder.mkdir()
    (folder/'config.yml').write_text(
        'testing: true\nRedis:\n  Host: 127.0.0.2\nBackboneRedis:\n  Host: 127.0.0.3\n'
        'UUIDCache:\n  Backend: net.frozenorb.qlib.uuid.impl.BukkitUUIDCache\n')


class TabViewer(Viewer):
    def __init__(self, port, protocol):
        self.first_inventory = None
        self.rows = {}
        self.headers = []
        self.slots = None
        self.awaiting_respawn = False
        self.respawns = 0
        self.respawn_packets = 0
        self.health_scores = []
        self.below_name = False
        self.flight_flags = []
        self.orb_sounds = 0
        self.orbs_at_final_kill = []
        self.corpses = {}
        self.labels = []
        self.holo_moves = []
        self.board_targets = []
        super().__init__(port, protocol)

    def receive(self):
        k, pkt = super().receive()
        data = pkt.getvalue()[pkt.tell():]

        if args.holograms and k in (0x0f, 0x1c, 0x18):
            buf = io.BytesIO(data)
            entity = number(buf) if self.protocol == 47 or k == 0x0f else int.from_bytes(buf.read(4), 'big')
            if k == 0x18:
                self.holo_moves.append((entity, struct.unpack('>iii', buf.read(12))))
            elif k == 0x1c:
                self.labels.append((entity, buf.read()))
            else:
                kind = buf.read(1)[0]
                body = buf.read()
                if kind == (30 if self.protocol == 47 else 100):
                    self.labels.append((entity, body))
                if kind == (30 if self.protocol == 47 else 55) and entity >= 0x80000000:
                    x, _, z = struct.unpack('>iii', body[:12])
                    if x == -301.5 * 32 and z == 1469.5 * 32 and b'\x0a\x10' not in body[21:]:
                        self.board_targets.append(entity)
        if k == 0x1a and data[4:] == bytes([3]):
            # Entity Status uses a fixed-width ID even on protocol 47.
            entity = int.from_bytes(data[:4], 'big')
            if entity >= 0x80000000:
                self.corpses[entity] = []
        if k == 0x17 and self.corpses:
            move = io.BytesIO(data)
            entity = number(move) if self.protocol == 47 else int.from_bytes(move.read(4), 'big')
            if entity in self.corpses:
                self.corpses[entity].append(struct.unpack('>bbb', move.read(3)))
        if k == 0x30 and data[:1] == b'\0' and self.first_inventory is None:
            self.first_inventory = data
        if k == 1:
            self.slots = data[7]
        if k == 6 and struct.unpack('>f', data[:4])[0] <= 0 and not self.awaiting_respawn:
            self.awaiting_respawn = True
            self.send(0x16, b'\0')
        if k == 7:
            self.respawn_packets += 1
        if k == 7 and self.awaiting_respawn:
            self.awaiting_respawn = False
            self.respawns += 1
        if k == 2 and b'FINAL KILL!!' in data:
            self.orbs_at_final_kill.append(self.orb_sounds)
        if k == 0x29 and text(io.BytesIO(data)) == 'random.orb':
            self.orb_sounds += 1
        if k == 0x39:
            self.flight_flags.append(data[0] & 6)
        if k == 0x3d and data[:1] == b'\x02' and text(io.BytesIO(data[1:])) == 'HealthDisplay':
            self.below_name = True
        if k == 0x3c and b'HealthDisplay' in data:
            score = io.BytesIO(data)
            target = text(score)
            if score.read(1) == b'\0' and text(score) == 'HealthDisplay':
                value = number(score) if self.protocol == 47 else int.from_bytes(score.read(4), 'big')
                self.health_scores.append((target, value))
        if k == 0x47:
            self.headers.append(data)
        if k == 0x38 and self.protocol != 47:
            row = io.BytesIO(data)
            name = text(row)
            if row.read(1) == b'\x01':
                self.rows[name] = row.read(2)
            else:
                self.rows.pop(name, None)
        return k, pkt


def check_menus(client):
    # A later SetSlot or WindowItems must not mask an empty first login snapshot.
    first_inventory = client.first_inventory
    assert first_inventory and first_inventory[:3] == b'\x00\x00\x2d', client.protocol
    for item in (267, 276, 345, 340):  # Queue swords, compass and settings book
        assert struct.pack('>hbh', item, 1, 0) in first_inventory, (client.protocol, item)

    def opened(expected_size):
        packet = io.BytesIO(client.wait_for({0x2d}))
        window = packet.read(1)
        assert window and window != b'\0'
        if client.protocol == 47:
            kind = text(packet)
            assert kind in ('minecraft:chest', 'minecraft:container'), kind
        else:
            # ViaRewind maps unrecognised modern window identifiers to 0xff.
            kind = packet.read(1)
            assert kind == b'\0', (client.protocol, kind)
        title = text(packet)
        size = packet.read(1)[0]
        assert title and size == expected_size, (client.protocol, title, size)
        contents = client.wait_for({0x30})
        assert contents[:1] == window and int.from_bytes(contents[1:3], 'big') == size + 36
        return window, title

    def use(slot, item):
        client.send(9, struct.pack('>h', slot))
        pos = b'\xff' * (8 if client.protocol == 47 else 9)
        tag = b'\0' if client.protocol == 47 else b'\xff\xff'
        client.send(8, pos + b'\xff' + struct.pack('>hbh', item, 1, 0) + tag + bytes(3))

    client.send(1, string('/menu'))
    first, title = opened(54)
    client.send(0x0d, first)
    use(7, 345)  # Lobby compass
    second, via_item = opened(54)
    assert second != first and via_item == title
    client.send(0x0d, second)
    time.sleep(.65)  # Lobby item cooldown
    use(8, 340)  # Settings book
    book, settings = opened(27)
    # Read-only preference button, left click on slot 10.
    client.send(0x0e, book + struct.pack('>hBhBh', 10, 0, 1, 0, -1))
    child, preferences = opened(27)
    assert book != child and preferences != settings
    client.send(0x0d, child)
    client.send(9, b'\0\0')
    print('PASS', client.protocol, 'first hotbar, command, compass, settings and preferences windows', flush=True)


def prepare_practice(plugins):
    world = plugins.parent/'world'
    world.mkdir()
    (world/'schematics.json').write_text(json.dumps([dict(name='TestGrid', enabled=True, gridIndex=1)]))

    def spawn(x, yaw):
        return dict(world='world', x=x, y=4, z=87.5, yaw=yaw, pitch=0)

    bounds = dict(worldName='world', lowerX=80, lowerY=0, lowerZ=80, upperX=95, upperY=16, upperZ=95)
    arena = dict(schematic='TestGrid', copy=1, bounds=bounds, team1Spawn=spawn(83.5, -90),
                 team2Spawn=spawn(92.5, 90), spectatorSpawn=spawn(87.5, 0), eventSpawns=[])
    (world/'arenaInstances.json').write_text(json.dumps([arena]))
    with tempfile.TemporaryDirectory() as tmp:
        directory = Path(tmp)
        cp = os.pathsep.join(str(p) for p in [JAR, *args.plugin])
        subprocess.run([Path(os.environ['JAVA_HOME'])/'bin/javac', '--release', '17', '-proc:none',
                        '-classpath', cp, '-d', directory, HERE/'PracticeFixture.java'], check=True)
        with zipfile.ZipFile(plugins/'PracticeFixture.jar', 'w') as plugin:
            plugin.writestr('plugin.yml', 'name: PracticeFixture\nmain: PracticeFixture\nversion: 1\n'
                            'depend: [MicetPvP, packetevents]\ncommands:\n  practiceprobe: {}\n')
            for cls in directory.glob('PracticeFixture*.class'):
                plugin.write(cls, cls.name)


def configure_proxy(proxy):
    # Only the random secret of this disposable server is shared with this proxy.
    shutil.copyfile(proxy.parent/'forwarding.secret', proxy/'forwarding.secret')
    plugin = proxy/'plugins/bot-velocity'
    plugin.mkdir(parents=True)
    shutil.copyfile(args.bot, plugin.parent/'bot-velocity.jar')
    (plugin/'config.properties').write_text(
        'bungeeguard-secret-file=../../forwarding.secret\nbot-forwarded-ip=127.0.0.1\n', encoding='ascii')


def holograms(players, command, healthy):
    def phase(name):
        if not name.startswith('click'):
            command('practiceprobe holo-' + name)
        time.sleep(.7)
        command('say HOLO_END_' + name)
        for player in players:
            player.wait_for(set(), lambda: any(('HOLO_END_' + name).encode() in msg for _, msg in player.chat))
        healthy()

    def find(player, name):
        return [entity for entity, packet in player.labels if name.encode('utf8') in packet]

    def one(player, name):
        ids = set(find(player, name))
        assert len(ids) == 1, (player.protocol, name, ids, [s[:45] for _, s in player.labels[-4:]])
        return ids.pop()

    for player in players:
        for label in ('§b旧大厅', '§aLegacyBottom', '§bGlobalProbe', '§eRotateProbe'):
            one(player, label)

    modern = next(player for player in players if player.protocol == 47)
    before = one(modern, '§b旧大厅')
    for i, player in enumerate(players):
        # Right-click the rotating board's actual hitbox, including the ViaRewind slime.
        assert player.board_targets, player.protocol
        target = player.board_targets[-1]
        wire = varint(target) if player.protocol == 47 else struct.pack('>I', target)
        for viewer in players:
            viewer.labels.clear()
        player.send(5, struct.pack('>ff?', -90, 0, True))
        player.send(2, wire + bytes([0]))
        player.send(5, struct.pack('>ff?', 0, 0, True))
        phase('click' + str(i))
        for viewer in players:
            one(viewer, 'RotateProbe ' + ('BUILDUHC' if i % 2 == 0 else 'NODEBUFF'))
        print('PASS rotating leaderboard click', player.protocol, flush=True)

    phase('add')
    ids = {}
    for player in players:
        ids[player] = [one(player, name) for name in ('§bFuseA', 'Emerald Generator', '00:31')]
        player.holo_moves.clear()
    phase('update')
    for player in players:
        assert one(player, '§cFuseB') == ids[player][0]
        assert one(player, '00:30') == ids[player][2]
        assert any(x == -302.5 * 32 and z == 1469.5 * 32 for _, (x, _, z) in player.holo_moves), (
            player.protocol, player.holo_moves[-6:])
    phase('clear')
    for player in players:
        assert all(entity in player.destroy for entity in ids[player]), (player.protocol, ids[player], player.destroy)
        assert not find(player, 'deleted')
        print('PASS static text, both ELO boards, moving labels, generator and removal', player.protocol, flush=True)
    phase('away')
    assert before in modern.destroy
    modern.labels.clear()
    phase('back')
    assert one(modern, '§b旧大厅') == before
    for player in players:
        player.labels.clear()
    phase('reload')
    assert one(modern, '§b旧大厅') != before
    for player in players:
        one(player, '§bGlobalProbe')
        one(player, '§eRotateProbe')
    print('PASS visibility range, return and reload without HolographicDisplays or ProtocolLib', flush=True)


def practice(port, players, lines, command, healthy):
    # The three-slot fixture allows two normal players while the actual bot connects.
    players.pop(0).close()
    failures = []
    stop = threading.Event()

    def pump(client):
        try:
            while not stop.is_set():
                started = time.monotonic()
                client.wait_for(set(), lambda: stop.is_set() or time.monotonic() - started > 2)
        except Exception as exc:
            if not stop.is_set():
                failures.append(exc)

    legacy_pairs = {'bed', 'ground', 'sky', 'sumo', 'boxing', 'drop', 'drown', 'assist'}

    def run(phase):
        command('practiceprobe ' + phase)
        selected = False
        deadline = time.monotonic() + 38
        while time.monotonic() < deadline:
            healthy()
            if not selected and any(('SELECT_KIT ' + phase).encode() in line for line in lines):
                selected = True
                participants = (47,) if phase == 'bot' else (4, 5) if phase in legacy_pairs else (5, 47)
                for client in players:
                    if client.protocol in participants:
                        # Select the first kit with the normal held slot / use-item packets.
                        client.send(9, b'\x00\x00')
                        pos = b'\xff' * (8 if client.protocol == 47 else 9)
                        tag = b'\0' if client.protocol == 47 else b'\xff\xff'
                        client.send(8, pos + b'\xff' + struct.pack('>hbh', 403, 1, 0) + tag + bytes(3))
            if failures:
                raise failures[0]
            if any(b'AssertionError' in line or b'generated an exception' in line for line in lines):
                raise RuntimeError('Practice fixture error, see disposable console.log')
            if any(('PRACTICE_OK ' + phase + ' ').encode() in line for line in lines):
                print('PASS practice', phase, flush=True)
                return
            time.sleep(.2)
        raise TimeoutError(phase)

    try:
        for player in players:
            threading.Thread(target=pump, args=(player,), daemon=True).start()
        time.sleep(1.2)
        if args.bot:
            run('bot')
            assert any(b'PRACTICE_BOT_JOIN protocol=5' in line for line in lines)
        else:
            time.sleep(4.2)
        players.append(TabViewer(port, 4))
        threading.Thread(target=pump, args=(players[-1],), daemon=True).start()
        time.sleep(2)
        modern = next(c for c in players if c.protocol == 47)
        legacy = next(c for c in players if c.protocol == 5)
        def orb_counts():
            return {c.protocol: c.orb_sounds for c in players}

        # Both 1.7 versions get private feedback. Failures and native 1.8 stay silent.
        for client in players:
            client.orb_sounds = 0
        for action in ('info', 'create', 'info', 'disband'):
            for client in players:
                client.send(1, string('/p ' + action))
            time.sleep(1)
            healthy()
            if failures:
                raise failures[0]
            if action == 'create':
                assert orb_counts() == {4: 0, 5: 0, 47: 0}, orb_counts()
        assert orb_counts() == {4: 1, 5: 1, 47: 0}, orb_counts()
        print('PASS private Party info sound only for protocols 4 and 5', flush=True)

        legacy.flight_flags.clear()
        before = [client.respawn_packets for client in players]
        party_sounds = orb_counts()
        run('mixed')
        party_sounds[5] += 1
        assert orb_counts() == party_sounds, orb_counts()
        print('PASS uncredited death without a fall only notifies the victim', flush=True)
        for client in players:
            assert client.below_name and ('Test47', 16) in client.health_scores, (client.protocol, client.health_scores)
            if client.protocol != 4:
                for score in (20, 14):
                    assert ('Test47', score) in client.health_scores, (client.protocol, client.health_scores)
        assert not any(legacy.flight_flags), legacy.flight_flags
        print('PASS below-name scores and grounded elimination', flush=True)
        for client in players:
            client.corpses.clear()
        run('corpse')
        assert orb_counts() == party_sounds, orb_counts()
        sign = next(int(line.split(b'CORPSE_DIRECTION ')[1]) for line in lines if b'CORPSE_DIRECTION ' in line)
        assert not legacy.corpses, legacy.corpses
        for client in (modern, next(c for c in players if c.protocol == 4)):
            assert len(client.corpses) == 1, (client.protocol, client.corpses, client.spawn[-8:], client.destroy[-8:])
            entity, steps = next(iter(client.corpses.items()))
            assert entity in client.spawn and entity in client.destroy, (client.protocol, entity)
            dx = sum(x for x, _, _ in steps)
            rise = [y for _, y, _ in steps]
            assert len(steps) == 18 and dx * sign > 0, (client.protocol, steps)
            assert max(rise) > 0 and min(rise) < 0, (client.protocol, steps)
            print('PASS corpse physics', client.protocol, 'dx', dx, 'vertical', rise, flush=True)

        for client in players:
            client.corpses.clear()
        run('farbody')
        assert orb_counts() == party_sounds, orb_counts()
        distant = next(c for c in players if c.protocol == 4)
        assert not distant.corpses and not legacy.corpses and len(modern.corpses) == 1, (
            distant.corpses, legacy.corpses, modern.corpses)
        print('PASS corpse visibility at 2 and 40 blocks with view distance 3', flush=True)

        # Expected random.orb packets per client, including native BlockFight score feedback.
        expected_orbs = {
            'sky': {4: 1, 5: 1},       # uncredited fall
            'sumo': {4: 1, 5: 1},      # water, no PlayerDeathEvent
            'drop': {4: 1, 5: 1},      # lethal fall damage, no player credit
            'drown': {4: 1},           # other environmental death without credit
            'assist': {4: 1, 5: 1},    # drowning with a previous hit
            'boxing': {5: 1},          # one winning hit, no death supplement
            'bed': {4: 2, 5: 2},       # self-fall with a bed, then credited void defeat
            'fireball': {5: 2},        # attacker lost their bed, then credited void defeat
            'emerald': {5: 2},         # last respawn, then void defeat
            'block': {5: 1, 47: 1},    # winning point, no additional death sounds
            'ground': {},              # direct player final kill
        }
        for mode, expected in expected_orbs.items():
            victim = distant if mode in legacy_pairs else legacy if mode == 'emerald' else modern
            for client in players:
                client.orbs_at_final_kill.clear()
            victim.flight_flags.clear()
            baseline_sounds = orb_counts()
            run(mode)
            if args.holograms and mode == 'fireball':
                for viewer in (modern, legacy):
                    fuse = {entity for entity, data in viewer.labels if '§b6.00'.encode() in data}
                    assert len(fuse) == 1, (viewer.protocol, fuse)
                    entity = fuse.pop()
                    assert any(e == entity and '§b5.'.encode() in data for e, data in viewer.labels)
                    assert entity in viewer.destroy, viewer.protocol
                print('PASS Fireball Fight TNT countdown and removal on 1.7 and 1.8', flush=True)
            for protocol, count in expected.items():
                baseline_sounds[protocol] += count
            assert orb_counts() == baseline_sounds, (mode, baseline_sounds, orb_counts())
            if mode in ('bed', 'fireball', 'emerald', 'ground'):
                for client in (victim, modern if mode == 'emerald' else legacy):
                    before_final = baseline_sounds[client.protocol] - int(mode != 'ground' and client.protocol != 47)
                    assert client.orbs_at_final_kill == [before_final], (
                        mode, client.protocol, client.orbs_at_final_kill, before_final)
            if mode in ('bed', 'fireball', 'emerald'):
                assert 6 in victim.flight_flags and victim.flight_flags[-1] == 0, (mode, victim.flight_flags)
            else:
                assert not any(victim.flight_flags), (mode, victim.flight_flags)
        print('PASS respawn, falls, environment, Sumo, winning scores and silent direct final kill', flush=True)
        for client, baseline in zip(players, before):
            assert client.respawns == 0 and not client.awaiting_respawn, ('death screen', client.protocol)
            assert client.respawn_packets == baseline, ('unexpected respawn', client.protocol, baseline, client.respawn_packets)
        print('PASS respawn flight, void defeat without death screen and single lobby return', flush=True)
        run('replay')
    finally:
        stop.set()


def main():
    args.jar = JAR
    args.audit = args.no_compression = False
    validate_jar(JAR)
    verify()
    with zipfile.ZipFile(PLUGIN) as jar:
        for name in jar.namelist():
            assert not name.startswith(('org/bukkit/', 'net/minecraft/server/', 'com/comphenix/')), name
            if name.endswith('.class'):
                body = jar.read(name)
                assert b'v1_7_R4' not in body and b'com/comphenix/' not in body, name
    args.plugin = [ROOT/'reference-1.8/plugins'/name for name in
                   ('ViaVersion-5.13.2.jar', 'ViaBackwards-5.13.2.jar', 'ViaRewind-4.2.1.jar')]
    args.plugin.extend([TARGET/PROVIDER, TARGET/LITE, args.plugins/'qLib/target/qLib.jar', AQUA,
                        args.plugins/'Killeffect/target/aKilleffect-1.0-SNAPSHOT.jar',
                        MP/'lib/worldedit-bukkit-6.1.jar', PLUGIN])
    if args.bridge:
        args.plugin.append(args.bridge)
    if args.lunar:
        args.plugin.append(MP/'lib/LunarClient-API-4c84083.jar')
    out = ROOT/'target/r3-smoke'
    out.mkdir(parents=True, exist_ok=True)
    with stores() as ports, backend(args, out, configure_plugins=lambda p: configure(p, ports)) as (folder, port, lines, command, _):
        proxy = None
        players = []

        def healthy():
            if args.bot and any(b'handleDisconnection() called twice' in ln for ln in lines):
                raise RuntimeError('duplicate backend disconnect')
            if proxy is not None and b'ERROR]' in (folder/'velocity/console.log').read_bytes():
                raise RuntimeError('Check the disposable velocity/console.log')
            if any(b'Match win migration failed' in ln or b'LinkageError' in ln or b'NoSuchMethodError' in ln
                   or b'ERROR]' in ln or b'Exception:' in ln or b'WARN]: java.' in ln or
                   b'[MicetPvP] Disabling' in ln for ln in lines):
                raise RuntimeError('Check the disposable console.log')

        try:
            if args.velocity:
                proxy, port = run_proxy(folder, args, port, None,
                                        configure_proxy=configure_proxy if args.bot else None)
            time.sleep(1)
            healthy()
            for protocol in (4, 5, 47):
                if players:
                    time.sleep(4.2)
                players.append(TabViewer(port, protocol))
                print('joined', protocol, flush=True)
                healthy()
            time.sleep(2.5)
            if args.bridge:
                assert any(b'[MicetSiteBridge] Bridge is disabled.' in line for line in lines)
            assert any(b'[AquaCore] Redis: Enabled' in line for line in lines)
            assert any(b'[MicetPvP] Unified bot cleanup registered' in line for line in lines)
            assert any(b'Bot admission protocol=2 secret-loaded=true' in line for line in lines)
            assert not any(b'lost connection:' in line for line in lines)
            command('say TAB_TEST_END')
            for viewer in players:
                viewer.wait_for(set(), lambda: any(b'TAB_TEST_END' in msg for _, msg in viewer.chat))
                healthy()
                print('tab', viewer.protocol, viewer.slots, len(viewer.rows), len(viewer.info), len(viewer.headers), flush=True)
            for viewer in players:
                if viewer.protocol == 47:
                    assert viewer.slots == 3
                    assert any(b'Micet' in data for data in viewer.headers)
                    for player in players:
                        assert any(string(player.name) in data for data in viewer.info)
                else:
                    assert viewer.slots == 60
                    assert set(viewer.rows) == {f'§0§0§0§0§0§{i // 16:x}§{i % 16:x}§r' for i in range(60)}
            print('PASS mixed R3 tab with ViaRewind, Grim, PacketEvents and practice plugins', flush=True)
            for viewer in players:
                check_menus(viewer)
                healthy()
            if args.holograms:
                holograms(players, command, healthy)
            if args.practice:
                practice(port, players, lines, command, healthy)
        finally:
            for viewer in players:
                viewer.close()
            time.sleep(.6)
            if proxy is not None:
                try:
                    proxy.communicate(b'shutdown\n', timeout=15)
                except subprocess.TimeoutExpired:
                    proxy.kill()
                    proxy.wait(timeout=10)
                    raise
                assert proxy.returncode == 0
                assert b'ERROR]' not in (folder/'velocity/console.log').read_bytes()
            if sys.exc_info()[0] is None:
                healthy()
                if args.bot:
                    log = (folder/'velocity/console.log').read_bytes()
                    assert log.count(b'Bot duel started:') == 1
                    assert log.count(b'Direct bot connection:') == 1
                    assert b'disconnected before backend acceptance' not in log, 'unexpected bot retry'
                    assert b'Stopping 0 bot sessions before proxy shutdown' in log, 'bot session leak'
                    print('PASS proxy bot accepted, no retry and no sessions left', flush=True)


if __name__ == '__main__':
    main()
