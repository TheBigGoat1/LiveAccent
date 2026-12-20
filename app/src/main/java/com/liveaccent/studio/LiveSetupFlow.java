package com.liveaccent.studio;

/** Single source of truth for the setup card and speaking gate. No inferred TikTok LIVE status. */
final class LiveSetupFlow {
    enum Step { CHOOSE, GUIDE, PREPARE_VOICE, CONFIRM_MALE, PREPARE_LANGUAGES, PREPARE_ASR,
        START_PAIR, WAIT_PAIR, INCOMPATIBLE_PC, SEND_PC_TEST, WAIT_PC_TEST, SHARE_CAMERA, WAIT_CAMERA,
        CONFIRM_STUDIO, PHONE_PERMISSIONS, PHONE_PERMISSION_SETTINGS, INSTALL_TIKTOK, OPEN_TIKTOK, CONFIRM_TIKTOK, SCREEN_SAMPLE, WAIT_SCREEN_SAMPLE, CONFIRM_SCREEN_SAMPLE, CHECK_SCREEN_MIC, WAIT_SCREEN_MIC, START_PRIVATE, WAIT_LISTENER, ENTER_KEY, CONNECTING,
        START_SPEAKING, SPEAK_MORE, VERIFY_LISTENER, VERIFIED, PREPARING }
    static final class State {
        int route;
        boolean connecting,connected,hasReceiver,pcIncompatible,voiceReady,maleReady,languageReady,
            asrNeeded,asrReady,preparing,pcTestPlayed,pcTestPending,sharing,cameraFrames,studioConfirmed,
            phonePermissions,phonePermissionSettings,tiktokAvailable,tiktokReturned,screenArmed,screenSamplePlayed,screenSamplePending,screenSampleConfirmed,screenMicReady,screenMicPending,listenerOnline,speaking,generated,viewerConfirmed;
    }
    static Step next(State s){
        if(s.route==0)return Step.CHOOSE;
        if(s.route!=1&&s.route!=2&&s.route!=6&&s.route!=7)return Step.GUIDE;
        if(s.connecting)return Step.CONNECTING;
        if(s.route==7){
            if(!s.hasReceiver)return Step.START_PAIR;
            if(!s.connected)return Step.WAIT_PAIR;
            if(s.pcIncompatible)return Step.INCOMPATIBLE_PC;
        }
        if(s.preparing)return Step.PREPARING;
        if(!s.voiceReady)return Step.PREPARE_VOICE;
        if(!s.maleReady)return Step.CONFIRM_MALE;
        if(!s.languageReady)return Step.PREPARE_LANGUAGES;
        if(s.route==7){
            if(!s.pcTestPlayed)return s.pcTestPending?Step.WAIT_PC_TEST:Step.SEND_PC_TEST;
            if(!s.sharing)return Step.SHARE_CAMERA;
            if(!s.cameraFrames)return Step.WAIT_CAMERA;
            if(!s.studioConfirmed)return Step.CONFIRM_STUDIO;
        }
        if(s.asrNeeded&&!s.asrReady)return Step.PREPARE_ASR;
        if(s.route==1){
            if(!s.phonePermissions)return s.phonePermissionSettings?Step.PHONE_PERMISSION_SETTINGS:Step.PHONE_PERMISSIONS;
            if(!s.tiktokAvailable)return Step.INSTALL_TIKTOK;
            if(!s.screenArmed)return s.tiktokReturned?Step.CONFIRM_TIKTOK:Step.OPEN_TIKTOK;
            if(!s.screenSamplePlayed)return s.screenSamplePending?Step.WAIT_SCREEN_SAMPLE:Step.SCREEN_SAMPLE;
            if(!s.screenSampleConfirmed)return Step.CONFIRM_SCREEN_SAMPLE;
            if(!s.screenMicReady)return s.screenMicPending?Step.WAIT_SCREEN_MIC:Step.CHECK_SCREEN_MIC;
        }
        if(s.route==2&&!s.connected)return Step.ENTER_KEY;
        if(s.route==6){
            if(!s.hasReceiver)return Step.START_PRIVATE;
            if(!s.listenerOnline)return Step.WAIT_LISTENER;
        }
        if(s.speaking){
            if(s.viewerConfirmed)return Step.VERIFIED;
            return s.generated?Step.VERIFY_LISTENER:Step.SPEAK_MORE;
        }
        return Step.START_SPEAKING;
    }
    static boolean guided(int route){return route==1||route==2||route==6||route==7;}
    static boolean canStart(State s){return !guided(s.route)||next(s)==Step.START_SPEAKING;}
    static int phase(Step s){
        switch(s){
            case CHOOSE:case GUIDE:return 1;
            case START_PAIR:case WAIT_PAIR:case INCOMPATIBLE_PC:case PREPARE_VOICE:case CONFIRM_MALE:
            case PREPARE_LANGUAGES:case PREPARE_ASR:case PREPARING:case PHONE_PERMISSIONS:case PHONE_PERMISSION_SETTINGS:case INSTALL_TIKTOK:case OPEN_TIKTOK:case CONFIRM_TIKTOK:case START_PRIVATE:
            case WAIT_LISTENER:case ENTER_KEY:case CONNECTING:return 2;
            default:return 3;
        }
    }
}
