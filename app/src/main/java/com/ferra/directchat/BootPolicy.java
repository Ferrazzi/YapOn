package com.ferra.directchat;

/** Local-only startup decision. Never overrides a suspended Tor connection. */
final class BootPolicy {
    static final String BOOT="android.intent.action.BOOT_COMPLETED", UPDATED="android.intent.action.MY_PACKAGE_REPLACED";
    static boolean accepts(String action){return BOOT.equals(action)||UPDATED.equals(action);}
    static boolean mayStart(boolean unlocked,boolean configured,String name,boolean torEnabled,boolean autoStart){
        return unlocked&&configured&&name!=null&&!name.trim().isEmpty()&&torEnabled&&autoStart;
    }
    /** A redundant automatic request must not stop an already running, manually started service. */
    static boolean mayContinue(boolean configured,String name,boolean torEnabled,boolean autoStart,boolean automatic,boolean running){
        return configured&&name!=null&&!name.trim().isEmpty()&&torEnabled&&(!automatic||autoStart||running);
    }
}
