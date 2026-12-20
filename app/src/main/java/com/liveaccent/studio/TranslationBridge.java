package com.liveaccent.studio;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import java.util.function.Consumer;

/** Preload only the selected language pair. No model download happens while broadcasting. */
final class TranslationBridge {
    private Translator client;private int generation;
    boolean prepared,preparing;
    void configure(String source,String target){
        close();
        if(!StudioConfig.needsTranslation(source,target)){prepared=true;return;}
        client=Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(StudioConfig.language(source)).setTargetLanguage(StudioConfig.language(target)).build());
    }
    void prepare(Consumer<Boolean> result){
        if(prepared){result.accept(true);return;}
        if(preparing||client==null){result.accept(false);return;}
        preparing=true;int ticket=generation;
        client.downloadModelIfNeeded(new DownloadConditions.Builder().requireWifi().build())
            .addOnSuccessListener(v->{if(ticket==generation){preparing=false;prepared=true;result.accept(true);}})
            .addOnFailureListener(e->{if(ticket==generation){preparing=false;prepared=false;result.accept(false);}});
    }
    void translate(String text,Consumer<String> result){
        if(!prepared){result.accept(null);return;}
        if(client==null){result.accept(text);return;}
        int ticket=generation;
        client.translate(text)
            .addOnSuccessListener(value->{if(ticket==generation)result.accept(value);})
            .addOnFailureListener(e->{if(ticket==generation)result.accept(null);});
    }
    void close(){generation++;prepared=false;preparing=false;if(client!=null){client.close();client=null;}}
}
