package com.maxxiewang.hometheater.lite;
import java.util.Locale;
/** Labels describe only tracks actually supplied by the current stream. */
final class TvTrackLabels {
    static String language(String value){
        if(value==null||value.trim().isEmpty()||value.equalsIgnoreCase("und"))return "未标明语言";
        try{Locale l=Locale.forLanguageTag(value.replace('_','-'));String name=l.getDisplayLanguage(Locale.SIMPLIFIED_CHINESE);return name.isEmpty()?value:name;}catch(Exception e){return value;}
    }
    static String video(int width,int height,int bitrate,String codec){
        String dimensions=width>0&&height>0?width+"×"+height:height>0?height+"p":"画质未标明";
        String rate=bitrate>0?" · "+String.format(Locale.ROOT,"%.1f Mbps",bitrate/1000000.0):"";
        return dimensions+rate+(codec==null||codec.isEmpty()?"":" · "+codec);
    }
    static String audio(String lang,int channels,String name){
        String description=language(lang)+(channels>0?" · "+channels+"声道":"");
        return name==null||name.isEmpty()?description:name+" · "+description;
    }
}
