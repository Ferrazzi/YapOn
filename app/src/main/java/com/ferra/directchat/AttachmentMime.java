package com.ferra.directchat;
import java.util.Locale;
final class AttachmentMime {
    static final String APK="application/vnd.android.package-archive";
    static String resolve(String name,String mime){
        String n=FileWire.safeName(name).toLowerCase(Locale.ROOT),m=FileWire.safeMime(mime);
        if(n.endsWith(".apk")||m.equals(APK)||m.equals("application/x-android-package"))return APK;
        if(!m.equals("application/octet-stream")&&!m.equals("application/zip")&&!m.equals("application/x-zip-compressed"))return m;
        String ext=n.substring(n.lastIndexOf('.')+1);
        switch(ext){
            case "pdf":return "application/pdf";case "zip":return "application/zip";case "txt":return "text/plain";case "csv":return "text/csv";
            case "doc":return "application/msword";case "docx":return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "xls":return "application/vnd.ms-excel";case "xlsx":return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "pptx":return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case "jpg":case "jpeg":return "image/jpeg";case "png":return "image/png";case "webp":return "image/webp";case "gif":return "image/gif";
            case "mp4":return "video/mp4";case "mkv":return "video/x-matroska";case "mp3":return "audio/mpeg";case "m4a":return "audio/mp4";
            case "vcf":return "text/vcard";case "json":return "application/json";case "epub":return "application/epub+zip";
            default:return m;
        }
    }
}
