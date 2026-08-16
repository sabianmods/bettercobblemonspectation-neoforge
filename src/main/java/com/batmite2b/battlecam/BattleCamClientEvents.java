package com.batmite2b.battlecam;

import com.batmite2b.battlecam.client.BattleCamClient;
import com.batmite2b.battlecam.client.BattleCamHud;
import com.batmite2b.battlecam.client.BattleCamPerspectiveController;
import com.batmite2b.battlecam.client.BattleScreenUtil;
import com.batmite2b.battlecam.client.BattleViewContext;
import com.batmite2b.battlecam.client.CobblemonBattleContextWatcher;
import com.batmite2b.battlecam.client.BattleCamKeybinds;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

public final class BattleCamClientEvents {
    private boolean pendingJoinHint = false;

    @SubscribeEvent
    public void onPlayerLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        this.pendingJoinHint = true;
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (this.pendingJoinHint && client.player != null) {
            this.pendingJoinHint = false;
            client.player.displayClientMessage(Component.translatable("message.battlecam.join_hint"), false);
        }

        BattleViewContext context = CobblemonBattleContextWatcher.poll();
        BattleCamClient.STATE.setContext(context, CobblemonBattleContextWatcher.currentBattleId());
        BattleCamClient.STATE.updateOwnBattleUiPause(BattleScreenUtil.isCobblemonBattleScreenOpen(client.screen));
        BattleCamKeybinds.handleInput(BattleCamClient.STATE);
        BattleCamClient.MEGA_SHOWDOWN_COMPAT.tick(client, BattleCamClient.STATE);
        BattleCamClient.SWITCH_WATCHER.tick(client, BattleCamClient.STATE);
        BattleCamClient.STATE.tick(client);
        BattleCamPerspectiveController.update(client);
    }

    @SubscribeEvent
    public void onRenderGui(RenderGuiEvent.Post event) {
        BattleCamHud.render(event.getGuiGraphics());
    }
}