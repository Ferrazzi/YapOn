package com.ferra.directchat;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.YuvImage;
import org.webrtc.*;
import org.webrtc.audio.JavaAudioDeviceModule;
import java.nio.ByteBuffer;
import java.util.*;
import java.io.*;
import java.util.zip.*;
final class CallManager {
    interface Callback{void onCallState(int state);void onRemoteStream(MediaStream stream);void onSignal(String data);void onCallEnded(String contactCode,boolean video,int endReason,long durationMs);}
    static final int END_NORMAL=0,END_MISSED=1,END_BUSY=2,END_FAILED=3,END_DECLINED=4;
    static final int IDLE=0,RINGING_OUT=1,RINGING_IN=2,ACTIVE=3,ENDED=4;
    private static boolean factoryReady;
    private final Context context;private final Callback callback;private final Handler handler=new Handler(Looper.getMainLooper());
    private PeerConnectionFactory factory;private PeerConnection peer;
    private AudioSource audioSource;private AudioTrack localAudio;
    private VideoCapturer capturer;private VideoSource videoSource;private VideoTrack localVideo;
    private SurfaceTextureHelper surfaceHelper;
    private EglBase eglBase;
    int state=IDLE;boolean muted,speaker;String contactCode="";long startTime;
    boolean videoEnabled;
    private String pendingOfferSignal;
    private Runnable offerRetry;
    private int iceRestarts;
    boolean torRelay;
    private NatTraversal natTraversal;
    private AudioRecord recorder;
    private android.media.AudioTrack player;
    private volatile boolean relayRunning;
    private Thread captureThread,playThread;
    private final LinkedList<byte[]> playQueue=new LinkedList<>();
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
        videoEnabled=false;iceRestarts=0;torRelay=false;initFactory();createPeer();createMedia();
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
        videoEnabled=video;iceRestarts=0;torRelay=false;initFactory();createPeer();createMedia();
        peer.setRemoteDescription(new SdpAdapter("setRemote"),offer);
        peer.createAnswer(new SdpAdapter("createAnswer"){
            public void onCreateSuccess(SessionDescription sdp){peer.setLocalDescription(new SdpAdapter("setLocal"),sdp);callback.onSignal("CSIG:ANSWER:"+(videoEnabled?"1":"0")+":"+compressSdp(sdp.description));}
        },mediaConstraints());
        state=ACTIVE;startTime=System.currentTimeMillis();
        startTorRelay();
        startNatTraversal();
        callback.onCallState(state);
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
        startTorRelay();
        startNatTraversal();
        handler.post(()->callback.onCallState(state));
    }
    void handleIce(String data){
        if(peer==null)return;
        try{String[]p=data.split(" ",3);peer.addIceCandidate(new IceCandidate(p[1],Integer.parseInt(p[0]),p[2]));}catch(Exception ignored){}
    }
    private void startNatTraversal(){
        if(natTraversal!=null)return;
        natTraversal=new NatTraversal(context,new NatTraversal.Listener(){
            public void onMappedAddress(String ip,int port,String method){
                handler.post(()->callback.onSignal("CSIG:DIRECT:"+method+":"+ip+":"+port));
            }
            public void onHolePunchSuccess(){
                Log.i("YapOn","Hole punch success, ICE should connect now");
            }
        });
        natTraversal.start();
    }
    void handleDirect(String data){
        try{
            String[]p=data.split(":");
            String method=p[0],ip=p[1];int port=Integer.parseInt(p[2]);
            Log.i("YapOn","Received DIRECT candidate: "+method+" "+ip+":"+port);
            if(natTraversal!=null)natTraversal.setRemoteEndpoint(ip,port);
            if(peer!=null){
                long prio=method.equals("upnp")?2130706431L:method.equals("stun")?2113929471L:2097152000L;
                String candidateSdp="candidate:nat 1 udp "+prio+" "+ip+" "+port+" typ srflx raddr 0.0.0.0 rport 0";
                peer.addIceCandidate(new IceCandidate("0",0,candidateSdp));
                peer.addIceCandidate(new IceCandidate("1",1,candidateSdp));
                Log.i("YapOn","Injected ICE candidate: "+candidateSdp);
            }
        }catch(Exception e){Log.e("YapOn","handleDirect error",e);}
    }
    void handleAudio(String b64){
        if(!torRelay||!relayRunning)return;
        try{
            byte[] ulaw=android.util.Base64.decode(b64,android.util.Base64.NO_WRAP);
            byte[] pcm=ulawToPcm(ulaw);
            synchronized(playQueue){playQueue.add(pcm);if(playQueue.size()>10)playQueue.removeFirst();}
        }catch(Exception ignored){}
    }
    void handleEnd(){endCall(false,END_NORMAL);}
    void handleBusy(){endCall(false,END_BUSY);}
    void endCall(boolean sendSignal){endCall(sendSignal,sendSignal?END_NORMAL:END_NORMAL);}
    void endCall(boolean sendSignal,int reason){
        if(state==IDLE||state==ENDED)return;
        pendingOfferSignal=null;handler.removeCallbacks(offerRetry);
        stopTorRelay();
        if(natTraversal!=null){natTraversal.stop();natTraversal=null;}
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
    void toggleMute(){
        muted=!muted;
        if(localAudio!=null)localAudio.setEnabled(!muted);
        callback.onCallState(state);
    }
    void toggleSpeaker(){
        speaker=!speaker;
        AudioManager am=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        am.setSpeakerphoneOn(speaker);
        if(torRelay&&player!=null){
            int stream=speaker?AudioManager.STREAM_MUSIC:AudioManager.STREAM_VOICE_CALL;
            am.setSpeakerphoneOn(speaker);
        }
        callback.onCallState(state);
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
        iceServers.add(PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun.nextcloud.com:443").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun.relay.metered.ca:80").createIceServer());
        iceServers.add(PeerConnection.IceServer.builder("stun:stun.stunprotocol.org:3478").createIceServer());
        PeerConnection.RTCConfiguration config=new PeerConnection.RTCConfiguration(iceServers);
        config.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;
        config.continualGatheringPolicy=PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY;
        config.tcpCandidatePolicy=PeerConnection.TcpCandidatePolicy.ENABLED;
        config.candidateNetworkPolicy=PeerConnection.CandidateNetworkPolicy.ALL;
        config.iceCandidatePoolSize=2;
        peer=factory.createPeerConnection(config,new PeerConnection.Observer(){
            public void onIceCandidate(IceCandidate ice){handler.post(()->callback.onSignal("CSIG:ICE:"+ice.sdpMLineIndex+":"+ice.sdpMid+":"+ice.sdp));}
            public void onIceCandidatesRemoved(IceCandidate[]c){}
            public void onAddStream(MediaStream stream){handler.post(()->callback.onRemoteStream(stream));}
            public void onTrack(RtpTransceiver transceiver){}
            public void onRemoveStream(MediaStream s){}
            public void onDataChannel(DataChannel c){}
            public void onRenegotiationNeeded(){}
            public void onIceConnectionChange(PeerConnection.IceConnectionState s){
                handler.post(()->{
                    Log.i("YapOn","ICE state: "+s);
                    if(s==PeerConnection.IceConnectionState.CONNECTED||s==PeerConnection.IceConnectionState.COMPLETED){
                        iceRestarts=0;
                        if(torRelay){
                            Log.i("YapOn","ICE connected, switching from Tor relay to WebRTC");
                            stopTorRelay();
                            callback.onCallState(state);
                        }
                        if(state==RINGING_OUT){state=ACTIVE;startTime=System.currentTimeMillis();callback.onCallState(state);}
                    }
                    if(s==PeerConnection.IceConnectionState.FAILED){
                        if(iceRestarts<2&&peer!=null){iceRestarts++;peer.restartIce();Log.i("YapOn","ICE restart #"+iceRestarts);return;}
                        Log.i("YapOn","ICE failed permanently, Tor relay active: "+torRelay);
                    }
                    if(s==PeerConnection.IceConnectionState.DISCONNECTED&&state==ACTIVE&&!torRelay){
                        Log.i("YapOn","ICE disconnected, restarting Tor relay");
                        startTorRelay();
                        callback.onCallState(state);
                    }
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

    // --- Tor audio relay ---
    private static final int SAMPLE_RATE=8000;
    private static final int CHUNK_MS=100;
    private static final int CHUNK_SAMPLES=SAMPLE_RATE*CHUNK_MS/1000;

    private void startTorRelay(){
        if(torRelay)return;
        torRelay=true;relayRunning=true;
        if(localAudio!=null){localAudio.setEnabled(false);}
        AudioManager am=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        am.setMode(AudioManager.MODE_IN_COMMUNICATION);
        am.setSpeakerphoneOn(speaker);
        Log.i("YapOn","Tor relay started");
        captureThread=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
            int bufSize=Math.max(AudioRecord.getMinBufferSize(SAMPLE_RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT),CHUNK_SAMPLES*2);
            try{
                recorder=new AudioRecord(MediaRecorder.AudioSource.MIC,SAMPLE_RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,bufSize);
                if(recorder.getState()!=AudioRecord.STATE_INITIALIZED){Log.e("YapOn","AudioRecord init failed");return;}
                recorder.startRecording();
                short[] pcmBuf=new short[CHUNK_SAMPLES];
                while(relayRunning){
                    int read=recorder.read(pcmBuf,0,CHUNK_SAMPLES);
                    if(read>0&&!muted){
                        byte[] ulaw=pcmToUlaw(pcmBuf,read);
                        String b64=android.util.Base64.encodeToString(ulaw,android.util.Base64.NO_WRAP);
                        handler.post(()->callback.onSignal("CSIG:AUDIO:"+b64));
                    }
                }
            }catch(Exception e){Log.e("YapOn","Capture error",e);
            }finally{
                if(recorder!=null){try{recorder.stop();}catch(Exception ignored){}try{recorder.release();}catch(Exception ignored){}recorder=null;}
            }
        },"tor-audio-capture");
        captureThread.start();
        int playBufSize=Math.max(android.media.AudioTrack.getMinBufferSize(SAMPLE_RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT),CHUNK_SAMPLES*2*4);
        player=new android.media.AudioTrack(AudioManager.STREAM_VOICE_CALL,SAMPLE_RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,playBufSize,android.media.AudioTrack.MODE_STREAM);
        player.play();
        playThread=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
            byte[] silence=new byte[CHUNK_SAMPLES*2];
            while(relayRunning){
                byte[] pcm;
                synchronized(playQueue){pcm=playQueue.isEmpty()?null:playQueue.removeFirst();}
                if(pcm!=null)player.write(pcm,0,pcm.length);
                else{try{Thread.sleep(CHUNK_MS/2);}catch(InterruptedException e){break;}}
            }
        },"tor-audio-play");
        playThread.start();
    }

    private void stopTorRelay(){
        relayRunning=false;
        if(captureThread!=null){captureThread.interrupt();captureThread=null;}
        if(playThread!=null){playThread.interrupt();playThread=null;}
        if(recorder!=null){try{recorder.stop();}catch(Exception ignored){}try{recorder.release();}catch(Exception ignored){}recorder=null;}
        if(player!=null){try{player.stop();}catch(Exception ignored){}try{player.release();}catch(Exception ignored){}player=null;}
        synchronized(playQueue){playQueue.clear();}
        if(torRelay){
            Log.i("YapOn","Tor relay stopped");
            if(localAudio!=null)localAudio.setEnabled(!muted);
        }
        torRelay=false;
    }

    private static byte[] pcmToUlaw(short[] pcm,int len){
        byte[] out=new byte[len];
        for(int i=0;i<len;i++){
            int s=pcm[i];
            int sign=(s>>8)&0x80;
            if(sign!=0)s=-s;
            if(s>32635)s=32635;
            s+=0x84;
            int exp=7;
            for(int expMask=0x4000;(s&expMask)==0&&exp>0;exp--,expMask>>=1);
            int mantissa=(s>>(exp+3))&0x0F;
            out[i]=(byte)(~(sign|(exp<<4)|mantissa));
        }
        return out;
    }

    private static byte[] ulawToPcm(byte[] ulaw){
        byte[] out=new byte[ulaw.length*2];
        for(int i=0;i<ulaw.length;i++){
            int u=~(ulaw[i]&0xFF);
            int sign=(u&0x80);
            int exp=(u>>4)&0x07;
            int mantissa=u&0x0F;
            int s=(((mantissa<<3)+0x84)<<exp)-0x84;
            if(sign!=0)s=-s;
            out[i*2]=(byte)(s&0xFF);
            out[i*2+1]=(byte)((s>>8)&0xFF);
        }
        return out;
    }

    void release(){
        if(state!=IDLE&&state!=ENDED)endCall(true);
        stopTorRelay();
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
