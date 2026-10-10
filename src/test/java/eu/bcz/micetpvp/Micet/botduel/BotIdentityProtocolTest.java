package eu.bcz.micetpvp.Micet.botduel;

import gg.mineral.bot.identity.BotIdentityProtocol;
import org.junit.Test;
import java.util.*;
import java.util.function.Function;
import static org.junit.Assert.*;

public class BotIdentityProtocolTest {
    private final Function<byte[],byte[]> signer=raw -> BotIdentityProtocol.sign("identity-test-secret",raw);
    private BotIdentityProtocol.Registration registration() {
        return new BotIdentityProtocol.Registration(UUID.randomUUID(),"ABC123",UUID.randomUUID(),"Micet",gg.mineral.bot.identity.BotUuid.create(),"_ABC123",1000000L);
    }
    @Test public void signedRegistrationRoundTripsAndBindsEveryField() throws Exception {
        BotIdentityProtocol.Registration r=registration();
        byte[] raw=BotIdentityProtocol.registration(r,signer);
        assertTrue(r.sameIdentity(BotIdentityProtocol.readRegistration(raw,signer)));
        raw[raw.length-33]^=1;
        try { BotIdentityProtocol.readRegistration(raw,signer); fail(); }
        catch(java.io.IOException expected) { }
    }
    @Test public void invalidSignatureAndStaleRequestAreRejected() throws Exception {
        BotIdentityProtocol.Registration r=registration();
        byte[] raw=BotIdentityProtocol.registration(r,signer);
        try { BotIdentityProtocol.readRegistration(raw,bytes -> BotIdentityProtocol.sign("wrong",bytes)); fail(); }
        catch(java.io.IOException expected) { }
        try { r.validate(1045001L); fail(); } catch(java.io.IOException expected) { }
        r.validate(1000000L);
    }
    @Test public void responseIsBoundToTheRegistrationAndBotUuid() throws Exception {
        BotIdentityProtocol.Registration r=registration();
        BotIdentityProtocol.Reply reply=BotIdentityProtocol.readReply(BotIdentityProtocol.reply(r,true,"READY",signer),signer);
        assertEquals(r.id,reply.id); assertEquals(r.botUuid,reply.botUuid);
        assertEquals(r.server,reply.server); assertEquals(r.token,reply.token); assertTrue(reply.accepted);
    }
    @Test public void historicalNamesAcceptFourAndSixCharactersWithoutBroadPrefixes() {
        assertTrue(BotUsernameRules.matchesLegacy("NODEBUFF4HFT","NODEBUFF"));
        assertTrue(BotUsernameRules.matchesLegacy("NODEBUFFKGFLF5","NODEBUFF"));
        assertFalse(BotUsernameRules.matchesLegacy("NODEBUFFRealPlayer","NODEBUFF"));
        assertFalse(BotUsernameRules.matchesLegacy("NODEBUFFabcd","NODEBUFF"));
        assertTrue(BotUsernameRules.matchesLegacy("ABCDEFGHIJKLAB12","abcdefghijklmnop"));
    }

    @Test public void historicalAuditIncludesOriginalThreeCharacterNames() {
        assertTrue(BotUsernameRules.matchesLegacy("BOT_BUILDUHCFR5", "BuildUHC"));
        assertTrue(BotUsernameRules.matchesLegacy("NOMISPLACEkVE", "NoMisplace"));
        assertTrue(BotUsernameRules.matchesCurrent("_NLTXHR"));
        assertFalse(BotUsernameRules.matchesLegacy("BOT_BUILDUHC", "BuildUHC"));
        assertFalse(BotUsernameRules.matchesLegacy("BOT_BUILDUHCFR56", "BuildUHC"));
        assertFalse(BotUsernameRules.matchesLegacy("NOMISPLACEplayer", "NoMisplace"));
        assertFalse(BotUsernameRules.matchesLegacy("BOT_OTHERKITFR5", "BuildUHC"));
    }
    @Test public void unmarkedRandomUuidCannotRegisterOnStatelessBackend() throws Exception {
        BotIdentityProtocol.Registration r=registration();
        BotIdentityProtocol.Registration old=new BotIdentityProtocol.Registration(r.id,r.token,r.ownerUuid,r.server,UUID.randomUUID(),r.name,r.timestamp);
        try { old.validate(r.timestamp); fail("Unmarked UUID must be rejected"); }
        catch(java.io.IOException expected) { }
    }
    @Test public void validV2RegistrationUsesReservedRandomUuid() throws Exception {
        BotIdentityProtocol.Registration r=registration();
        assertEquals(2, BotIdentityProtocol.VERSION);
        assertTrue(gg.mineral.bot.identity.BotUuid.isBot(r.botUuid));
        r.validate(r.timestamp);
    }
}
