package dev.alaindustrial.gametest;

import dev.alaindustrial.gametest.visual.ShotRecorder;
import dev.alaindustrial.gametest.visual.VisualWorld;
import dev.alaindustrial.visual.ShotGroup;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.InteractionHand;

/**
 * The L3 frame of the item-pipe filter's screen (MOD-641), a step of {@link ScreensClientGameTest}'s screen
 * lane kept in a file of its own so that lane stays under the class size limit.
 */
final class ItemFilterScreenShot {

    private ItemFilterScreenShot() {}

    /**
     * The item-pipe filter's screen (MOD-641), opened from the hand as a right-click in the air does: an
     * allow list with three samples, so the frame shows filled and empty cells and the green "only these" mode.
     */
    static void capture(ClientGameTestContext context,
            TestSingleplayerContext singleplayer) {
        TestServerContext server = singleplayer.getServer();
        VisualWorld.awaitNoScreen(context);

        server.runCommand("clear @p");
        server.runCommand("give @p alaindustrial:item_pipe_filter[alaindustrial:item_filter={cells:["
                + "{item:\"minecraft:iron_ingot\"},{item:\"minecraft:gold_ingot\"},{},{item:\"minecraft:coal\"}],"
                + "allow_list:true}]");
        context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
        context.waitTicks(5);

        context.runOnClient(mc -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        try {
            context.waitFor(mc -> mc.gui.screen() != null);
        } catch (RuntimeException | AssertionError e) {
            throw new AssertionError("[SCREENS] the item-pipe filter did not open its screen on right-click - "
                    + "the item's use handler or its screen registration is broken", e);
        }
        ShotRecorder.capture("gui_item_filter_allow_list", ShotGroup.GUI, "item_filter",
                ShotRecorder.rules("R-GUI-01"),
                "Item-pipe filter opened from the hand (MOD-641): the 3x3 sample cells in an orange frame holding "
                        + "iron, gold, an empty cell and coal, the mode button on the right with the green only-these "
                        + "tick, and the player inventory below");
        VisualWorld.awaitNoScreen(context);
        server.runCommand("clear @p");
    }
}
