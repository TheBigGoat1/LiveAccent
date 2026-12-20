package com.liveaccent.studio;
import org.junit.Test;
import static org.junit.Assert.*;
public class StudioConfigTest {
 @Test public void defaultAmerican(){assertEquals("US",StudioConfig.locale("unknown").getCountry());}
 @Test public void supportedAccents(){for(String code:StudioConfig.ACCENTS)assertEquals(code,StudioConfig.locale(code).toLanguageTag());}
 @Test public void captureOnlyExplicitRoutes(){assertFalse(StudioConfig.mediaCapture(0));assertTrue(StudioConfig.mediaCapture(1));assertFalse(StudioConfig.mediaCapture(2));assertTrue(StudioConfig.mediaCapture(3));assertFalse(StudioConfig.mediaCapture(4));assertTrue(StudioConfig.mediaCapture(5));}
 @Test public void screenShareForcesAudio(){assertTrue(StudioConfig.audioOutput(1,false));assertFalse(StudioConfig.audioOutput(0,false));assertTrue(StudioConfig.audioOutput(0,true));}
 @Test public void safeIndex(){assertEquals(0,StudioConfig.clampIndex(-2,6));assertEquals(5,StudioConfig.clampIndex(22,6));}
 @Test public void directAndPrivateRoutes(){assertTrue(StudioConfig.directAvailable());assertTrue(StudioConfig.remote(2));assertTrue(StudioConfig.remote(6));assertFalse(StudioConfig.mediaCapture(6));assertEquals(StudioConfig.ROUTES.length,StudioConfig.ROUTE_GUIDES.length);}
}
