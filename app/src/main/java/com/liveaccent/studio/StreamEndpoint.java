package com.liveaccent.studio;
import java.net.URI;
final class StreamEndpoint {
    static String make(String server,String key){
        server=server.trim();key=key.trim();
        if(key.isEmpty()||key.length()>1024||key.matches(".*[\\s#].*")||server.length()>1024)throw new IllegalArgumentException();
        try{URI uri=new URI(server);if(!("rtmp".equalsIgnoreCase(uri.getScheme())||"rtmps".equalsIgnoreCase(uri.getScheme()))||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null||uri.getQuery()!=null)throw new IllegalArgumentException();
            String endpoint=server.replaceAll("/+$","")+"/"+key;new URI(endpoint);return endpoint;
        }catch(Exception e){throw new IllegalArgumentException("Invalid authorized RTMP endpoint");}
    }
}
