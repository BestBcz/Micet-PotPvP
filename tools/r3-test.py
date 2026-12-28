"""Load the migrated stack on an isolated loopback R3 server and examine translated packets."""
import argparse
from contextlib import contextmanager
import io
import os
from pathlib import Path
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
parser.add_argument('--lunar', action='store_true')
parser.add_argument('--velocity', type=Path)
parser.add_argument('--proxy-java', type=Path, default=Path(os.environ['JAVA_HOME'])/'bin/java')
parser.add_argument('--eula-agreed', action='store_true', required=True)
args = parser.parse_args()
sys.path.insert(0, str(args.core.resolve()/'tools/r3'))
from disguise_test import Viewer
from smoke import JAR, ROOT, backend, run_proxy, text, string, validate_jar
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
        if len(answer) != 4 or answer[0] != b'PORTS':
            raise RuntimeError('Failed to start the three isolated stores')
        ports = list(map(int, answer[1:]))
        if len(set(ports)) != 3 or min(ports) <= 0:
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
    (plugins.parent/'forwarding.secret').write_text(os.urandom(32).hex(), encoding='ascii')
    if args.lunar:
        lunar = plugins/'LunarClientAPI'
        lunar.mkdir()
        (lunar/'config.yml').write_text('kick-player:\n  enabled: false\n', encoding='utf-8')
    folder = plugins/'MicetPvP'
    folder.mkdir()
    (folder/'config.yml').write_text(
        f'Mongo:\n  Host: 127.0.0.1\n  Port: {ports[0]}\n  Auth:\n    Enabled: false\n'
        f'LocalRedis:\n  Host: 127.0.0.1\n  Port: {ports[1]}\n'
        f'BackboneRedis:\n  Host: 127.0.0.1\n  Port: {ports[2]}\n', encoding='utf-8')
    folder = plugins/'AquaCore'
    folder.mkdir()
    (folder/'database.yml').write_text(
        'DATABASE-TYPE: FLAT_FILE\nREDIS:\n  ENABLED: false\n  HOST: 127.0.0.2\n  PORT: 1\n  PASSWORD: ""\n')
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
        self.rows = {}
        self.headers = []
        self.slots = None
        super().__init__(port, protocol)

    def receive(self):
        k, pkt = super().receive()
        data = pkt.getvalue()[pkt.tell():]
        if k == 1:
            self.slots = data[7]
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
    if args.lunar:
        args.plugin.append(MP/'lib/LunarClient-API-4c84083.jar')
    out = ROOT/'target/r3-smoke'
    out.mkdir(parents=True, exist_ok=True)
    with stores() as ports, backend(args, out, configure_plugins=lambda p: configure(p, ports)) as (folder, port, lines, command, _):
        proxy = None
        players = []

        def healthy():
            if any(b'ERROR]' in ln or b'Exception:' in ln or b'WARN]: java.' in ln or
                   b'[MicetPvP] Disabling' in ln for ln in lines):
                raise RuntimeError('Check the disposable console.log')

        try:
            if args.velocity:
                proxy, port = run_proxy(folder, args, port, None)
            time.sleep(1)
            healthy()
            for protocol in (4, 5, 47):
                if players:
                    time.sleep(4.2)
                players.append(TabViewer(port, protocol))
                print('joined', protocol, flush=True)
                healthy()
            time.sleep(2.5)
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
            print('PASS mixed R3 tab with ViaRewind, Grim, PacketEvents and practice plugins')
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


if __name__ == '__main__':
    main()
