package com.liveaccent.studio;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import androidx.camera.core.ImageProxy;
import java.io.ByteArrayOutputStream;

/** Latest portrait frame only. Never requests audio or records a file. */
final class CameraFrameEncoder {
    static byte[] encode(ImageProxy image, boolean hd) {
        Bitmap source=null,rotated=null,cropped=null,scaled=null;
        try {
            source=image.toBitmap();
            int rotation=image.getImageInfo().getRotationDegrees();
            if(rotation!=0){Matrix m=new Matrix();m.setRotate(rotation);rotated=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),m,true);}
            else rotated=source;
            // Center crop to 9:16, without upscaling lower-resolution camera output.
            int w=rotated.getWidth(),h=rotated.getHeight();
            int cw=Math.max(1,Math.min(w,(int)(h*9L/16))),ch=Math.max(1,Math.min(h,(int)(w*16L/9)));
            cropped=Bitmap.createBitmap(rotated,(w-cw)/2,(h-ch)/2,cw,ch);
            double factor=Math.min(1.0,Math.min((hd?1080.0:720.0)/cw,(hd?1920.0:1280.0)/ch));
            int outW=Math.max(1,(int)Math.round(cw*factor)),outH=Math.max(1,(int)Math.round(ch*factor));
            scaled=Bitmap.createScaledBitmap(cropped,outW,outH,true);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            if(!scaled.compress(Bitmap.CompressFormat.JPEG,hd?83:77,out))return null;
            byte[] jpeg=out.toByteArray();return jpeg.length<=LanAudioServer.MAX_FRAME?jpeg:null;
        }catch(RuntimeException error){return null;}
        finally {
            if(scaled!=null&&scaled!=cropped&&scaled!=rotated&&scaled!=source)scaled.recycle();
            if(cropped!=null&&cropped!=rotated&&cropped!=source)cropped.recycle();
            if(rotated!=null&&rotated!=source)rotated.recycle();
            if(source!=null)source.recycle();
        }
    }
}
