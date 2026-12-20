package com.ferra.directchat;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import org.webrtc.*;
import org.webrtc.audio.JavaAudioDeviceModule;
import java.util.*;
import java.io.*;
import java.util.zip.*;
final class CallManager {
    interface Callback{void onCallState(int state);void onRemoteStream(MediaStream stream);void onRemoteVideo(VideoTrack track);void onSignal(String data);void onCallEnded(String contactCode,boolean video,int endReason,long durationMs);}
    static final int END_NORMAL=0,END_MISSED=1,END_BUSY=2,END_FAILED=3,END_DECLINED=4;
    static final int IDLE=0,RINGING_OUT=1,RINGING_IN=2,ACTIVE=3,ENDED=4;
    private static boolean factoryReady;
    private final Context context;private final Callback callback;private final Handler handler=new Handler(Looper.getMainLooper());
    private PeerConnectionFactory factory;private PeerConnection peer;
    private AudioSource audioSource;private AudioTrack localAudio;
    private VideoCapturer capturer;private VideoSource videoSource;private VideoTrack localVideo;
    private SurfaceTextureHelper surfaceHelper;
    private EglBase eglBase;
    int state=IDLE;boolean muted,speaker,videoEnabled;String contactCode="";long startTime;
    private String pendingOfferSignal;
    private Runnable offerRetry;
    CallManager(Context context,Callback callback){this.context=context.getApplicationContext();this.callback=callback;offerRetry=()->{if(state==RINGING_OUT&&pendingOfferSignal!=null){callback.onSignal(pendingOfferSignal);handler.postDelayed(offerRetry,3000);}};}
    EglBase egl(){if(eglBase==null)eglBase=EglBase.create();return eglBase;}
    private JavaAudioDeviceModule audioDeviceModule;
    void initFactory(){
        if(!factoryReady){PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions());factoryReady=true;}
        PeerConnectionFactory.Options options=new PeerConnectionFactory.Options();
        audioDeviceModule=JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule();
        DefaultVideoEncoderFactory encoderFactory=new DefaultVideoEncoderFactory(egl().getEglBaseContext(),true,true);
        DefaultVideoDecoderFactory decoderFactory=new DefaultVideoDecoderFactory(egl().getEglBaseContext());
        factory=PeerConnectionFactory.builder()
            .setOptions(options)
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory();
        audioDeviceModule.release();
    }
    void startCall(boolean video){
        if(state!=IDLE)return;
        videoEnabled=video;initFactory();createPeer();createMedia();
        peer.createOffer(new SdpAdapter("createOffer"){
            public void onCreateSuccess(SessionDescription sdp){
                peer.setLocalDescription(new SdpAdapter("setLocal"),sdp);
                pendingOfferSignal="CSIG:OFFER:"+(video?"1":"0")+":"+compressSdp(sdp.description);
                callback.onSignal(pendingOfferSignal);
                handler.postDelayed(offerRetry,3000);
            }
        },mediaConstraints());
        state=RINGING_OUT;startTime=System.currentTimeMillis();callback.onCallState(state);
    }
    void acceptCall(SessionDescription offer,boolean video){
        if(state!=RINGING_IN)return;
        videoEnabled=video;initFactory();createPeer();createMedia();
        peer.setRemoteDescription(new SdpAdapter("setRemote"),offer);
        peer.createAnswer(new SdpAdapter("createAnswer"){
            public void onCreateSuccess(SessionDescription sdp){peer.setLocalDescription(new SdpAdapter("setLocal"),sdp);callback.onSignal("CSIG:ANSWER:"+(videoEnabled?"1":"0")+":"+compressSdp(sdp.description));}
        },mediaConstraints());
        state=ACTIVE;startTime=System.currentTimeMillis();callback.onCallState(state);
    }
    void handleOffer(String data){
        if(state==RINGING_IN)return;
        if(state!=IDLE){callback.onSignal("CSIG:BUSY");return;}
        boolean video=data.charAt(0)=='1';
        String sdp=data.substring(2);
        videoEnabled=video;state=RINGING_IN;pendingOffer=new SessionDescription(SessionDescription.Type.OFFER,sdp);
        handler.post(()->callback.onCallState(state));
    }
    private SessionDescription pendingOffer;
    SessionDescription getPendingOffer(){return pendingOffer;}
    void handleAnswer(String data){
        if(state!=RINGING_OUT||peer==null)return;
        pendingOfferSignal=null;handler.removeCallbacks(offerRetry);
        boolean video=data.charAt(0)=='1';videoEnabled=video;
        String sdp=data.substring(2);
        peer.setRemoteDescription(new SdpAdapter("setRemote"),new SessionDescription(SessionDescription.Type.ANSWER,sdp));
        state=ACTIVE;startTime=System.currentTimeMillis();
        handler.post(()->callback.onCallState(state));
    }
    void handleIce(String data){
        if(peer==null)return;
        try{String[]p=data.split(" ",3);peer.addIceCandidate(new IceCandidate(p[1],Integer.parseInt(p[0]),p[2]));}catch(Exception ignored){}
    }
    void handleEnd(){endCall(false,END_NORMAL);}
    void handleBusy(){endCall(false,END_BUSY);}
    void endCall(boolean sendSignal){endCall(sendSignal,sendSignal?END_NORMAL:END_NORMAL);}
    void endCall(boolean sendSignal,int reason){
        if(state==IDLE||state==ENDED)return;
        pendingOfferSignal=null;handler.removeCallbacks(offerRetry);
        if(sendSignal)callback.onSignal("CSIG:END");
        int prevState=state;boolean wasVideo=videoEnabled;String code=contactCode;
        long duration=state==ACTIVE?System.currentTimeMillis()-startTime:0;
        if(prevState==RINGING_IN&&sendSignal)reason=END_DECLINED;
        else if(prevState==RINGING_OUT&&!sendSignal)reason=END_MISSED;
        state=ENDED;
        if(localAudio!=null){localAudio.setEnabled(false);localAudio.dispose();localAudio=null;}
        if(localVideo!=null){localVideo.setEnabled(false);localVideo.dispose();localVideo=null;}
        if(capturer!=null){try{capturer.stopCapture();}catch(Exception ignored){}capturer.dispose();capturer=null;}
        if(surfaceHelper!=null){surfaceHelper.dispose();surfaceHelper=null;}
        if(audioSource!=null){audioSource.dispose();audioSource=null;}
        if(videoSource!=null){videoSource.dispose();videoSource=null;}
        if(peer!=null){peer.close();peer=null;}
        if(factory!=null){factory.dispose();factory=null;}
        pendingOffer=null;contactCode="";
        int endReason=reason;
        handler.post(()->{
            callback.onCallEnded(code,wasVideo,endReason,duration);
            callback.onCallState(ENDED);
        });
        handler.postDelayed(()->{state=IDLE;callback.onCallState(IDLE);},1500);
    }
    void toggleMute(){muted=!muted;if(localAudio!=null)localAudio.setEnabled(!muted);callback.onCallState(state);}
    void toggleSpeaker(){
        speaker=!speaker;
        AudioManager am=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        am.setSpeakerphoneOn(speaker);callback.onCallState(state);
    }
    void toggleVideo(){
        videoEnabled=!videoEnabled;
        if(videoEnabled&&localVideo==null&&factory!=null)startVideo();
        if(localVideo!=null)localVideo.setEnabled(videoEnabled);
        callback.onCallState(state);
    }
    void switchCamera(){if(capturer instanceof CameraVideoCapturer)((CameraVideoCapturer)capturer).switchCamera(null);}
    private void createPeer(){
        List<PeerConnection.IceServer> iceServers=new ArrayList<>();
        iceServers.add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer());
        PeerConnection.RTCConfiguration config=new PeerConnection.RTCConfiguration(iceServers);
        config.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;
        config.continualGatheringPolicy=PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY;
        peer=factory.createPeerConnection(config,new PeerConnection.Observer(){
            public void onIceCandidate(IceCandidate ice){handler.post(()->callback.onSignal("CSIG:ICE:"+ice.sdpMLineIndex+":"+ice.sdpMid+":"+ice.sdp));}
            public void onIceCandidatesRemoved(IceCandidate[]c){}
            public void onAddStream(MediaStream stream){handler.post(()->callback.onRemoteStream(stream));}
            public void onTrack(RtpTransceiver transceiver){
                MediaStreamTrack track=transceiver.getReceiver().track();
                if(track instanceof VideoTrack){VideoTrack vt=(VideoTrack)track;handler.post(()->callback.onRemoteVideo(vt));}
            }
            public void onRemoveStream(MediaStream s){}
            public void onDataChannel(DataChannel c){}
            public void onRenegotiationNeeded(){}
            public void onIceConnectionChange(PeerConnection.IceConnectionState s){
                handler.post(()->{
                    if(s==PeerConnection.IceConnectionState.CONNECTED&&state==RINGING_OUT){
                        state=ACTIVE;startTime=System.currentTimeMillis();callback.onCallState(state);
                    }
                    if(s==PeerConnection.IceConnectionState.DISCONNECTED||s==PeerConnection.IceConnectionState.FAILED)endCall(true,END_FAILED);
                });
            }
            public void onIceConnectionReceivingChange(boolean b){}
            public void onIceGatheringChange(PeerConnection.IceGatheringState s){}
            public void onSignalingChange(PeerConnection.SignalingState s){}
            public void onConnectionChange(PeerConnection.PeerConnectionState s){}
        });
    }
    private void createMedia(){
        MediaConstraints ac=new MediaConstraints();
        audioSource=factory.createAudioSource(ac);
        localAudio=factory.createAudioTrack("audio0",audioSource);
        localAudio.setEnabled(true);
        peer.addTrack(localAudio);
        AudioManager am=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        am.setMode(AudioManager.MODE_IN_COMMUNICATION);
        am.setSpeakerphoneOn(speaker);
        if(videoEnabled)startVideo();
    }
    private void startVideo(){
        capturer=createCameraCapturer();
        if(capturer==null)return;
        surfaceHelper=SurfaceTextureHelper.create("CaptureThread",egl().getEglBaseContext());
        videoSource=factory.createVideoSource(capturer.isScreencast());
        capturer.initialize(surfaceHelper,context,videoSource.getCapturerObserver());
        capturer.startCapture(640,480,30);
        localVideo=factory.createVideoTrack("video0",videoSource);
        localVideo.setEnabled(true);
        peer.addTrack(localVideo);
    }
    VideoTrack getLocalVideoTrack(){return localVideo;}
    private VideoCapturer createCameraCapturer(){
        CameraEnumerator enumerator=new Camera2Enumerator(context);
        for(String name:enumerator.getDeviceNames())if(enumerator.isFrontFacing(name))return enumerator.createCapturer(name,null);
        for(String name:enumerator.getDeviceNames())return enumerator.createCapturer(name,null);
        return null;
    }
    private MediaConstraints mediaConstraints(){
        MediaConstraints mc=new MediaConstraints();
        mc.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveAudio","true"));
        mc.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveVideo",videoEnabled?"true":"false"));
        return mc;
    }
    void release(){
        if(state!=IDLE&&state!=ENDED)endCall(true);
        if(eglBase!=null){eglBase.release();eglBase=null;}
        AudioManager am=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        am.setMode(AudioManager.MODE_NORMAL);am.setSpeakerphoneOn(false);
    }
    static String compressSdp(String sdp){
        try{ByteArrayOutputStream bos=new ByteArrayOutputStream();GZIPOutputStream gz=new GZIPOutputStream(bos);gz.write(sdp.getBytes(java.nio.charset.StandardCharsets.UTF_8));gz.close();return android.util.Base64.encodeToString(bos.toByteArray(),android.util.Base64.NO_WRAP);}catch(Exception e){return android.util.Base64.encodeToString(sdp.getBytes(java.nio.charset.StandardCharsets.UTF_8),android.util.Base64.NO_WRAP);}
    }
    static String decompressSdp(String b64){
        try{byte[] data=android.util.Base64.decode(b64,android.util.Base64.NO_WRAP);GZIPInputStream gz=new GZIPInputStream(new ByteArrayInputStream(data));ByteArrayOutputStream bos=new ByteArrayOutputStream();byte[] buf=new byte[1024];int n;while((n=gz.read(buf))!=-1)bos.write(buf,0,n);gz.close();return bos.toString("UTF-8");}catch(Exception e){return new String(android.util.Base64.decode(b64,android.util.Base64.NO_WRAP),java.nio.charset.StandardCharsets.UTF_8);}
    }
    static class SdpAdapter implements SdpObserver{
        private final String tag;SdpAdapter(String tag){this.tag=tag;}
        public void onCreateSuccess(SessionDescription sdp){}
        public void onSetSuccess(){}
        public void onCreateFailure(String s){android.util.Log.e("YapOn","SDP "+tag+": "+s);}
        public void onSetFailure(String s){android.util.Log.e("YapOn","SDP "+tag+": "+s);}
    }
}
