package com.liveaccent.studio;

/** Event-driven, single-step automation. External launches and recording require a user action. */
final class PhoneSetupActions {
    enum Event { TIKTOK_CONFIRMED, SAMPLE_FINISHED, VIEWER_CONFIRMED, MIC_PASSED }
    enum Action { NONE, PLAY_SAMPLE, ASK_VIEWER, ASK_MIC, OPEN_CAMERA }
    static Action next(Event event, LiveSetupFlow.State state, boolean foreground, boolean busy) {
        if(!foreground || busy || state.route!=1)return Action.NONE;
        LiveSetupFlow.Step step=LiveSetupFlow.next(state);
        switch(event){
            case TIKTOK_CONFIRMED: return step==LiveSetupFlow.Step.SCREEN_SAMPLE?Action.PLAY_SAMPLE:Action.NONE;
            case SAMPLE_FINISHED: return step==LiveSetupFlow.Step.CONFIRM_SCREEN_SAMPLE?Action.ASK_VIEWER:Action.NONE;
            case VIEWER_CONFIRMED: return step==LiveSetupFlow.Step.CHECK_SCREEN_MIC?Action.ASK_MIC:Action.NONE;
            case MIC_PASSED: return step==LiveSetupFlow.Step.START_SPEAKING?Action.OPEN_CAMERA:Action.NONE;
            default:return Action.NONE;
        }
    }
    // Android's rationale flag is false after a permanent denial, but also before the first prompt.
    // Remember each requested permission separately; a first-time permission must still use the normal prompt.
    static boolean needsPermissionSettings(boolean granted,boolean requested,boolean rationale){
        return !granted&&requested&&!rationale;
    }
}
