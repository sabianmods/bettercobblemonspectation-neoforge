package com.batmite2b.battlecam.client;

public final class BattleCamClient {
    public static final String MOD_ID = "battlecam";
    public static final BattleCamConfig CONFIG = BattleCamConfig.loadOrCreate();
    public static final BattleCamState STATE = new BattleCamState();
    public static final MegaShowdownCompat MEGA_SHOWDOWN_COMPAT = new MegaShowdownCompat();
    public static final BattleSwitchWatcher SWITCH_WATCHER = new BattleSwitchWatcher();
    public static final BattleGimmickMessageWatcher GIMMICK_MESSAGE_WATCHER = new BattleGimmickMessageWatcher();

    private BattleCamClient() {
    }
}