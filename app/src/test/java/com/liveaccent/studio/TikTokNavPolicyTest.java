package com.liveaccent.studio;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.liveaccent.studio.TikTokNavPolicy.*;

public class TikTokNavPolicyTest {
    @Test public void onlySupportedTikTokPackages(){
        assertTrue(allowedPackage("com.zhiliaoapp.musically"));
        assertTrue(allowedPackage("com.ss.android.ugc.trill"));
        assertFalse(allowedPackage("com.android.settings"));assertFalse(allowedPackage(null));
    }
    @Test public void exactLabelsNeverMatchBroadcast(){
        assertTrue(create(label("  Add  Post ")));assertTrue(liveTab(label("LIVE")));assertTrue(gaming(label("Mobile Gaming")));
        for(String s:new String[]{"Go LIVE","Start LIVE","End LIVE","Watch LIVE","LIVE now","Start screen sharing"}){
            assertFalse(create(label(s)));assertFalse(liveTab(label(s)));assertFalse(gaming(label(s)));
        }
    }
    @Test public void startHomeMustOpenCreateNotLiveViewer(){
        assertEquals(Action.CREATE,action(Stage.START,true,false,true,false,false,false,false));
        assertEquals(Action.WAIT,action(Stage.START,false,false,true,false,false,false,false));
    }
    @Test public void onlyCreatorScreenSelectsLive(){
        assertEquals(Action.LIVE,action(Stage.CREATE_OPENED,false,true,true,false,false,false,false));
        assertEquals(Action.WAIT,action(Stage.CREATE_OPENED,false,false,true,false,false,false,false));
        assertEquals(Action.WAIT,action(Stage.LIVE_OPENED,true,true,true,false,false,false,false));
    }
    @Test public void gamingRequiresLiveSetupMarker(){
        assertEquals(Action.WAIT,action(Stage.LIVE_OPENED,false,false,false,false,true,false,false));
        assertEquals(Action.GAMING,action(Stage.LIVE_OPENED,false,false,false,true,true,false,false));
        assertEquals(Action.STOP_GAMING_SELECTED,action(Stage.LIVE_OPENED,false,false,false,true,true,true,false));
    }
    @Test public void neverClicksIfAlreadyBroadcasting(){
        assertEquals(Action.STOP_ALREADY_LIVE,action(Stage.START,true,true,true,true,true,false,true));
        assertEquals(Action.WAIT,action(Stage.DONE,true,true,true,true,true,false,false));
    }
    @Test public void unknownOrAmbiguousControlWaits(){
        assertEquals(Action.WAIT,action(Stage.START,false,false,false,false,false,false,false));
        assertEquals(Action.WAIT,action(Stage.LIVE_OPENED,false,false,false,true,false,false,false));
    }
}
