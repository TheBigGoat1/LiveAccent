package com.liveaccent.studio;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.liveaccent.studio.PhoneSetupActions.*;

public class PhoneSetupActionsTest {
    private LiveSetupFlow.State armed(){
        LiveSetupFlow.State s=new LiveSetupFlow.State();s.route=1;s.voiceReady=s.maleReady=s.languageReady=s.phonePermissions=s.tiktokAvailable=s.screenArmed=true;return s;
    }
    @Test public void confirmationStartsSyntheticSampleOnly(){
        LiveSetupFlow.State s=armed();assertEquals(Action.PLAY_SAMPLE,next(Event.TIKTOK_CONFIRMED,s,true,false));
        s.screenArmed=false;assertEquals(Action.NONE,next(Event.TIKTOK_CONFIRMED,s,true,false));
    }
    @Test public void sampleCompletionPromptsViewerWithoutOpeningMic(){
        LiveSetupFlow.State s=armed();s.screenSamplePlayed=true;
        assertEquals(Action.ASK_VIEWER,next(Event.SAMPLE_FINISHED,s,true,false));
        assertEquals(Action.NONE,next(Event.VIEWER_CONFIRMED,s,true,false));
    }
    @Test public void viewerConfirmationPromptsForExplicitMicTest(){
        LiveSetupFlow.State s=armed();s.screenSamplePlayed=s.screenSampleConfirmed=true;
        assertEquals(Action.ASK_MIC,next(Event.VIEWER_CONFIRMED,s,true,false));
    }
    @Test public void onlySuccessfulMicCheckOpensCameraWithoutStartingSpeech(){
        LiveSetupFlow.State s=armed();s.screenSamplePlayed=s.screenSampleConfirmed=true;
        assertEquals(Action.NONE,next(Event.MIC_PASSED,s,true,false));s.screenMicReady=true;
        assertEquals(Action.OPEN_CAMERA,next(Event.MIC_PASSED,s,true,false));
    }
    @Test public void noAutomaticActionInBackgroundOrBusy(){
        LiveSetupFlow.State s=armed();
        assertEquals(Action.NONE,next(Event.TIKTOK_CONFIRMED,s,false,false));
        assertEquals(Action.NONE,next(Event.TIKTOK_CONFIRMED,s,true,true));
    }
    @Test public void noAutomaticActionIfRouteOrPermissionChanges(){
        LiveSetupFlow.State s=armed();s.phonePermissions=false;
        assertEquals(Action.NONE,next(Event.TIKTOK_CONFIRMED,s,true,false));
        s.phonePermissions=true;s.route=7;assertEquals(Action.NONE,next(Event.TIKTOK_CONFIRMED,s,true,false));
    }
    @Test public void firstRequestUsesAndroidPrompt(){assertFalse(needsPermissionSettings(false,false,false));}
    @Test public void deniedWithoutRationaleOpensAppSettings(){assertTrue(needsPermissionSettings(false,true,false));}
    @Test public void retryableDenialOrGrantedDoesNotOpenSettings(){
        assertFalse(needsPermissionSettings(false,true,true));assertFalse(needsPermissionSettings(true,true,false));
    }
}
