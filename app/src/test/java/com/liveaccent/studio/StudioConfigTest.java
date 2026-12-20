package com.liveaccent.studio;
import org.junit.Test;
import static org.junit.Assert.*;
public class StudioConfigTest {
 @Test public void defaultAmerican(){assertEquals("US",StudioConfig.locale("unknown").getCountry());}
 @Test public void supportedAccents(){for(String code:StudioConfig.ACCENTS)assertEquals(code,StudioConfig.locale(code).toLanguageTag());}
 @Test public void captureOnlyExplicitRoutes(){assertFalse(StudioConfig.mediaCapture(0));assertTrue(StudioConfig.mediaCapture(1));assertFalse(StudioConfig.mediaCapture(2));assertTrue(StudioConfig.mediaCapture(3));assertFalse(StudioConfig.mediaCapture(4));assertTrue(StudioConfig.mediaCapture(5));}
 @Test public void screenShareForcesAudio(){assertTrue(StudioConfig.audioOutput(1,false));assertFalse(StudioConfig.audioOutput(0,false));assertTrue(StudioConfig.audioOutput(0,true));}
 @Test public void safeIndex(){assertEquals(0,StudioConfig.clampIndex(-2,6));assertEquals(5,StudioConfig.clampIndex(22,6));}
 @Test public void bilingualAndAccentPolicy(){assertFalse(StudioConfig.needsTranslation("en-US","en-GB"));assertTrue(StudioConfig.needsTranslation("en-US","ar"));assertTrue(StudioConfig.needsTranslation("zh-CN","en-US"));assertEquals("zh",StudioConfig.language("zh-CN"));assertEquals("sw",StudioConfig.language("sw"));}
 @Test public void accentLocaleMatching(){assertFalse(StudioConfig.sameVoiceLocale(java.util.Locale.US,java.util.Locale.UK));assertTrue(StudioConfig.sameVoiceLocale(java.util.Locale.forLanguageTag("ar"),java.util.Locale.forLanguageTag("ar-SA")));}
 @Test public void fastPipelineRestricted(){assertTrue(StudioConfig.fastPipeline(6,false,true,true));assertTrue(StudioConfig.fastPipeline(2,false,true,true));assertFalse(StudioConfig.fastPipeline(1,false,true,true));assertFalse(StudioConfig.fastPipeline(6,true,true,true));assertFalse(StudioConfig.fastPipeline(6,false,false,true));assertFalse(StudioConfig.fastPipeline(6,false,true,false));}
 @Test public void boundedFifo(){PhraseQueue p=new PhraseQueue(2);assertFalse(p.offer(" ",0));assertTrue(p.offer(" first ",1));assertTrue(p.offer("second",2));assertTrue(p.full());assertFalse(p.offer("third",3));assertEquals("first",p.poll().text);assertEquals(2,p.poll().endedAt);assertNull(p.poll());p.offer("new",4);p.clear();assertEquals(0,p.size());}
 @Test public void directAndPrivateRoutes(){assertTrue(StudioConfig.directAvailable());assertTrue(StudioConfig.remote(2));assertTrue(StudioConfig.remote(6));assertFalse(StudioConfig.mediaCapture(6));assertEquals(StudioConfig.ROUTES.length,StudioConfig.ROUTE_GUIDES.length);}
}
