package com.liveaccent.studio;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.liveaccent.studio.LiveSetupFlow.*;

public class LiveSetupFlowTest {
    private State state(int route){State s=new State();s.route=route;return s;}
    private void readyVoice(State s){s.voiceReady=true;s.maleReady=true;s.languageReady=true;}
    @Test public void localPreviewStartsWithoutBroadcast(){State s=state(0);assertEquals(Step.CHOOSE,next(s));assertTrue(canStart(s));}
    @Test public void phoneSetupPreparesVoiceAndPermissionsBeforeTikTok(){
        State s=state(1);assertEquals(Step.PREPARE_VOICE,next(s));assertFalse(canStart(s));
        readyVoice(s);assertEquals(Step.PHONE_PERMISSIONS,next(s));s.phonePermissions=true;s.tiktokAvailable=true;
        assertEquals(Step.OPEN_TIKTOK,next(s));s.tiktokReturned=true;
        assertEquals(Step.CONFIRM_TIKTOK,next(s));assertFalse(canStart(s));
        s.screenArmed=true;assertEquals(Step.SCREEN_SAMPLE,next(s));s.screenSamplePending=true;
        assertEquals(Step.WAIT_SCREEN_SAMPLE,next(s));s.screenSamplePlayed=true;s.screenSamplePending=false;
        assertEquals(Step.CONFIRM_SCREEN_SAMPLE,next(s));s.screenSampleConfirmed=true;
        assertEquals(Step.CHECK_SCREEN_MIC,next(s));assertFalse(canStart(s));
        s.screenMicPending=true;assertEquals(Step.WAIT_SCREEN_MIC,next(s));
        s.screenMicReady=true;s.screenMicPending=false;
        assertEquals(Step.START_SPEAKING,next(s));assertTrue(canStart(s));
    }
    private State readyPhone(){State s=state(1);readyVoice(s);s.phonePermissions=s.tiktokAvailable=s.screenArmed=s.screenSamplePlayed=s.screenSampleConfirmed=s.screenMicReady=true;return s;}
    @Test public void deniedPermissionOpensSystemSettings(){State s=readyPhone();s.phonePermissions=false;s.phonePermissionSettings=true;assertEquals(Step.PHONE_PERMISSION_SETTINGS,next(s));assertFalse(canStart(s));}
    @Test public void missingTikTokRequiresInstall(){State s=readyPhone();s.tiktokAvailable=false;assertEquals(Step.INSTALL_TIKTOK,next(s));assertFalse(canStart(s));}
    @Test public void phoneTestRequiresActualGeneratedSpeech(){
        State s=readyPhone();s.speaking=true;assertEquals(Step.SPEAK_MORE,next(s));
        s.generated=true;assertEquals(Step.VERIFY_LISTENER,next(s));s.viewerConfirmed=true;
        assertEquals(Step.VERIFIED,next(s));s.screenArmed=false;assertEquals(Step.OPEN_TIKTOK,next(s));
    }
    @Test public void permissionRevokedCannotStart(){State s=readyPhone();s.phonePermissions=false;assertEquals(Step.PHONE_PERMISSIONS,next(s));assertFalse(canStart(s));}
    @Test public void samplePlaybackDoesNotProveViewerReceivedIt(){State s=readyPhone();s.screenSampleConfirmed=false;assertEquals(Step.CONFIRM_SCREEN_SAMPLE,next(s));assertFalse(canStart(s));}
    @Test public void failedMicrophoneProbeCannotStart(){State s=readyPhone();s.screenMicReady=false;assertEquals(Step.CHECK_SCREEN_MIC,next(s));assertFalse(canStart(s));}
    @Test public void pcPairBeforePhoneVoiceDownload(){State s=state(7);assertEquals(Step.START_PAIR,next(s));s.hasReceiver=true;assertEquals(Step.WAIT_PAIR,next(s));s.connected=true;assertEquals(Step.PREPARE_VOICE,next(s));s.pcIncompatible=true;assertEquals(Step.INCOMPATIBLE_PC,next(s));}
    @Test public void pcFullOrderedFlow(){State s=state(7);s.hasReceiver=true;s.connected=true;readyVoice(s);
        assertEquals(Step.SEND_PC_TEST,next(s));assertFalse(canStart(s));
        s.pcTestPending=true;assertEquals(Step.WAIT_PC_TEST,next(s));s.pcTestPlayed=true;assertEquals(Step.SHARE_CAMERA,next(s));
        s.sharing=true;assertEquals(Step.WAIT_CAMERA,next(s));s.cameraFrames=true;assertEquals(Step.CONFIRM_STUDIO,next(s));
        s.studioConfirmed=true;s.asrNeeded=true;assertEquals(Step.PREPARE_ASR,next(s));s.asrReady=true;assertTrue(canStart(s));
        s.connected=false;assertEquals(Step.WAIT_PAIR,next(s));assertFalse(canStart(s));}
    @Test public void preparationBlocksAnyConnection(){State s=state(2);s.preparing=true;assertEquals(Step.PREPARING,next(s));s.preparing=false;readyVoice(s);s.asrNeeded=true;assertEquals(Step.PREPARE_ASR,next(s));s.asrReady=true;assertEquals(Step.ENTER_KEY,next(s));s.connecting=true;assertEquals(Step.CONNECTING,next(s));s.connecting=false;s.connected=true;assertTrue(canStart(s));}
    @Test public void privateTestRequiresOnlineListener(){State s=state(6);readyVoice(s);assertEquals(Step.START_PRIVATE,next(s));s.hasReceiver=true;assertEquals(Step.WAIT_LISTENER,next(s));s.listenerOnline=true;assertTrue(canStart(s));}
    @Test public void maleAndTranslationAreDistinctGates(){State s=state(1);s.voiceReady=true;assertEquals(Step.CONFIRM_MALE,next(s));s.maleReady=true;assertEquals(Step.PREPARE_LANGUAGES,next(s));}
    @Test public void neverClaimVerifiedOnDisconnect(){State s=state(7);s.viewerConfirmed=true;s.speaking=true;assertEquals(Step.START_PAIR,next(s));s.hasReceiver=true;assertEquals(Step.WAIT_PAIR,next(s));}
    @Test public void missingCameraReopensGate(){State s=state(7);s.hasReceiver=s.connected=s.pcTestPlayed=s.sharing=s.studioConfirmed=true;readyVoice(s);assertEquals(Step.WAIT_CAMERA,next(s));assertFalse(canStart(s));}
}
