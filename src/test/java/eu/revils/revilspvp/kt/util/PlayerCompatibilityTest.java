package eu.revils.revilspvp.kt.util;

import eu.bcz.micetpvp.testutil.PostMatchFixture;
import org.bukkit.entity.Player;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PlayerCompatibilityTest {
    public interface WrappedPlayer extends Player {
        Handle getHandle();
    }

    public static final class Handle {
        public int ping = 47;
        public Window activeContainer = new Window();
    }

    public static final class Window {
        public int windowId;
    }

    @Test
    public void playerWrappersExposePingAndContainerThroughTheirHandle() throws Exception {
        try (PostMatchFixture ignored = new PostMatchFixture()) {
            WrappedPlayer player = mock(WrappedPlayer.class);
            Handle handle = new Handle();
            when(player.getHandle()).thenReturn(handle);
            assertEquals(47, PlayerUtils.getPing(player));
            assertFalse(PlayerUtils.hasOtherInventoryOpen(player));
            handle.activeContainer.windowId = 3;
            assertTrue(PlayerUtils.hasOtherInventoryOpen(player));
        }
    }

    public static final class Overloads {
        final String selected;
        public Overloads(Integer value) { selected = "boxed"; }
        public Overloads(int value) { selected = "primitive"; }
        public String accept(Integer value) { return "boxed"; }
        public String accept(int value) { return "primitive"; }
        public int primitiveOnly(int value) { return value; }
    }

    @Test
    public void reflectiveCallsPreferTheOriginalBoxedSignatureAndSupportPrimitives() throws Exception {
        try (PostMatchFixture ignored = new PostMatchFixture()) {
            Reflections reflection = Reflections.INSTANCE;
            Overloads target = (Overloads) reflection.callConstructor(Overloads.class, 1);
            assertEquals("boxed", target.selected);
            assertEquals("boxed", reflection.callMethod(target, "accept", 1));
            assertEquals(1, reflection.callMethod(target, "primitiveOnly", 1));
        }
    }
}
