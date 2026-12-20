package com.ferra.directchat;
import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.webrtc.*;

public final class CallActivity extends Activity {
    static final String EXTRA_CONTACT="call_contact",EXTRA_VIDEO="call_video",EXTRA_INCOMING="call_incoming";
    private static final String CALL_CHANNEL="veylo_call_v2";
    static final int CALL_NOTIFICATION_ID=200;
    private ChatRuntime runtime;
    private CallManager cm;
    private Handler timer=new Handler(Looper.getMainLooper());
    private SurfaceViewRenderer remoteView,localView;
    private TextView stateLabel,timerLabel,nameLabel;
    private ImageView avatarView;
    private LinearLayout controlBar;
    private View muteBtn,speakerBtn,videoBtn,cameraBtn;
    private View rootLayout;
    private View topInfo,bottomPanel;
    private Ringtone ringtone;
    private Vibrator vibrator;
    private boolean incoming,video,active,finishing;
    private android.os.PowerManager.WakeLock proximityLock;
    private boolean remoteInited,localInited;
    private boolean uiVisible=true,pipVisible=true;
    private String contactCode="",contactName="";

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=27)setShowWhenLocked(true);
        if(Build.VERSION.SDK_INT>=27)setTurnScreenOn(true);
        try{android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);proximityLock=pm.newWakeLock(android.os.PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,"YapOn:call_proximity");}catch(Exception ignored){}
        setVolumeControlStream(AudioManager.STREAM_VOICE_CALL);
        contactCode=getIntent().getStringExtra(EXTRA_CONTACT);
        video=getIntent().getBooleanExtra(EXTRA_VIDEO,false);
        incoming=getIntent().getBooleanExtra(EXTRA_INCOMING,false);
        try{runtime=ChatRuntime.get(this);}catch(Exception e){finish();return;}
        cm=runtime.callManager;
        ChatStore.Contact c=contactCode!=null?runtime.store.find(contactCode):null;
        contactName=c!=null?c.name:"";
        if(video)setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        else setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        buildUI();
        runtime.activeCallActivity=this;
        String action=getIntent().getAction();
        if("DECLINE".equals(action)){cancelCallNotification();if(cm!=null)cm.endCall(true,CallManager.END_DECLINED);finishCall();return;}
        boolean autoAnswer="ANSWER".equals(action)&&cm!=null&&cm.state==CallManager.RINGING_IN;
        if(autoAnswer){cancelCallNotification();acceptCall();incoming=false;}
        else if(incoming)startRinging();
        else startOutgoingTone();
        updateUI();
        cancelCallNotification();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if("DECLINE".equals(intent.getAction())){cancelCallNotification();if(cm!=null)cm.endCall(true,CallManager.END_DECLINED);finishCall();return;}
        if("ANSWER".equals(intent.getAction())&&cm!=null&&cm.state==CallManager.RINGING_IN){cancelCallNotification();stopRinging();acceptCall();updateUI();}
    }

    private void buildUI(){
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xFF1B1B1F);
        rootLayout=root;
        remoteView=new SurfaceViewRenderer(this);
        remoteView.setVisibility(View.GONE);
        root.addView(remoteView,new FrameLayout.LayoutParams(-1,-1));
        // tap to toggle UI
        root.setOnClickListener(v->{if(cm!=null&&cm.state==CallManager.ACTIVE&&video){uiVisible=!uiVisible;topInfo.animate().alpha(uiVisible?1f:0f).setDuration(200).start();bottomPanel.animate().alpha(uiVisible?1f:0f).setDuration(200).start();}});
        // top info
        LinearLayout center=new LinearLayout(this);center.setOrientation(LinearLayout.VERTICAL);center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(dp(24),dp(80),dp(24),0);
        topInfo=center;
        avatarView=new ImageView(this);avatarView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarView.setImageBitmap(createAvatar(contactName));
        GradientDrawable clip=new GradientDrawable();clip.setShape(GradientDrawable.OVAL);clip.setColor(0xFF5B8DEF);
        avatarView.setBackground(clip);avatarView.setClipToOutline(true);
        avatarView.setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View v,android.graphics.Outline o){o.setOval(0,0,v.getWidth(),v.getHeight());}});
        center.addView(avatarView,new LinearLayout.LayoutParams(dp(96),dp(96)));
        loadContactAvatar();
        gap(center,16);
        nameLabel=text(contactName,28,Color.WHITE,true);nameLabel.setGravity(Gravity.CENTER);
        center.addView(nameLabel,new LinearLayout.LayoutParams(-1,-2));gap(center,8);
        stateLabel=text(incoming?"Chiamata in arrivo…":"Connessione…",16,0xBBFFFFFF,false);stateLabel.setGravity(Gravity.CENTER);
        center.addView(stateLabel,new LinearLayout.LayoutParams(-1,-2));gap(center,8);
        timerLabel=text("",22,0xDDFFFFFF,false);timerLabel.setGravity(Gravity.CENTER);
        center.addView(timerLabel,new LinearLayout.LayoutParams(-1,-2));
        root.addView(center,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        // draggable local video PiP
        localView=new SurfaceViewRenderer(this);localView.setVisibility(View.GONE);
        FrameLayout.LayoutParams pipLp=new FrameLayout.LayoutParams(dp(110),dp(155));
        pipLp.gravity=Gravity.NO_GRAVITY;pipLp.leftMargin=getResources().getDisplayMetrics().widthPixels-dp(122);pipLp.topMargin=dp(60);
        root.addView(localView,pipLp);
        setupPipDrag();
        // bottom controls
        LinearLayout bottom=new LinearLayout(this);bottom.setOrientation(LinearLayout.VERTICAL);bottom.setGravity(Gravity.CENTER_HORIZONTAL);bottom.setPadding(dp(16),dp(16),dp(16),dp(40));
        bottomPanel=bottom;
        controlBar=new LinearLayout(this);controlBar.setOrientation(LinearLayout.HORIZONTAL);controlBar.setGravity(Gravity.CENTER);
        bottom.addView(controlBar,new LinearLayout.LayoutParams(-1,-2));
        if(incoming){
            LinearLayout incomingBar=new LinearLayout(this);incomingBar.setOrientation(LinearLayout.HORIZONTAL);incomingBar.setGravity(Gravity.CENTER);
            incomingBar.setTag("incoming_bar");
            incomingBar.addView(circleButton(0xFF4CAF50,"phone","Rispondi",()->acceptCall()),new LinearLayout.LayoutParams(dp(72),dp(72)));
            gap2(incomingBar,48);
            incomingBar.addView(circleButton(0xFFFF3B30,"call_end","Rifiuta",()->declineCall()),new LinearLayout.LayoutParams(dp(72),dp(72)));
            bottom.addView(incomingBar,0,new LinearLayout.LayoutParams(-1,-2));
            gap(bottom,16);
        }
        buildControls();
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        setContentView(root);
    }

    private void setupPipDrag(){
        localView.setOnTouchListener(new View.OnTouchListener(){
            float dx,dy;boolean dragged;
            public boolean onTouch(View v,MotionEvent e){
                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
                switch(e.getAction()){
                    case MotionEvent.ACTION_DOWN:dx=e.getRawX()-lp.leftMargin;dy=e.getRawY()-lp.topMargin;dragged=false;return true;
                    case MotionEvent.ACTION_MOVE:
                        float nx=e.getRawX()-dx,ny=e.getRawY()-dy;
                        if(Math.abs(nx-lp.leftMargin)>5||Math.abs(ny-lp.topMargin)>5)dragged=true;
                        int maxX=getResources().getDisplayMetrics().widthPixels-v.getWidth();
                        int maxY=getResources().getDisplayMetrics().heightPixels-v.getHeight();
                        lp.leftMargin=Math.max(0,Math.min((int)nx,maxX));lp.topMargin=Math.max(0,Math.min((int)ny,maxY));
                        v.setLayoutParams(lp);return true;
                    case MotionEvent.ACTION_UP:if(!dragged){pipVisible=!pipVisible;v.setAlpha(pipVisible?1f:0.15f);}return true;
                }
                return false;
            }
        });
    }

    private void buildControls(){
        controlBar.removeAllViews();
        if(cm==null)return;
        boolean isActive=cm.state==CallManager.ACTIVE;
        int btn=dp(56),gap=dp(10),endBtn=dp(62);
        muteBtn=circleButton(cm.muted?0xFF555555:0xFF3A3A3F,"mic"+(cm.muted?"_off":""),"Muto",()->{if(cm!=null)cm.toggleMute();buildControls();});
        controlBar.addView(muteBtn,new LinearLayout.LayoutParams(btn,btn));gap2(controlBar,10);
        speakerBtn=circleButton(cm.speaker?0xFF555555:0xFF3A3A3F,"speaker","Speaker",()->{if(cm!=null)cm.toggleSpeaker();buildControls();updateProximity();});
        controlBar.addView(speakerBtn,new LinearLayout.LayoutParams(btn,btn));gap2(controlBar,10);
        if(video){
            videoBtn=circleButton(cm.videoEnabled?0xFF555555:0xFF3A3A3F,"videocam","Video",()->{if(cm!=null){cm.toggleVideo();setupVideo();buildControls();updateProximity();}});
            controlBar.addView(videoBtn,new LinearLayout.LayoutParams(btn,btn));gap2(controlBar,10);
            if(cm.videoEnabled){
                cameraBtn=circleButton(0xFF3A3A3F,"switch_camera","Camera",()->{if(cm!=null)cm.switchCamera();});
                controlBar.addView(cameraBtn,new LinearLayout.LayoutParams(btn,btn));gap2(controlBar,10);
            }
        }
        if(!incoming||cm.state==CallManager.ACTIVE){
            View end=circleButton(0xFFFF3B30,"call_end","Termina",()->hangUp());
            controlBar.addView(end,new LinearLayout.LayoutParams(endBtn,endBtn));
        }
    }

    private View circleButton(int bgColor,String icon,String desc,Runnable action){
        FrameLayout frame=new FrameLayout(this);
        GradientDrawable bg=new GradientDrawable();bg.setShape(GradientDrawable.OVAL);bg.setColor(bgColor);
        frame.setBackground(bg);
        Glyph g=new Glyph(this,icon,Color.WHITE);
        FrameLayout.LayoutParams gp=new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.CENTER);
        frame.addView(g,gp);
        frame.setContentDescription(desc);
        frame.setOnClickListener(v->action.run());
        return frame;
    }

    private static final int CALL_ACCEPT_PERMS=301;
    private void acceptCall(){
        stopRinging();
        if(cm==null||cm.state!=CallManager.RINGING_IN)return;
        java.util.List<String> need=new java.util.ArrayList<>();
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)need.add(android.Manifest.permission.RECORD_AUDIO);
        if(video&&checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED)need.add(android.Manifest.permission.CAMERA);
        if(!need.isEmpty()){requestPermissions(need.toArray(new String[0]),CALL_ACCEPT_PERMS);return;}
        doAcceptCall();
    }
    private void doAcceptCall(){
        if(cm==null||cm.state!=CallManager.RINGING_IN)return;
        cm.acceptCall(cm.getPendingOffer(),video);
        incoming=false;
        View bar=findViewByTag("incoming_bar");if(bar!=null)bar.setVisibility(View.GONE);
        setupVideo();buildControls();updateUI();
    }
    @Override public void onRequestPermissionsResult(int code,String[]p,int[]result){
        super.onRequestPermissionsResult(code,p,result);
        if(code==CALL_ACCEPT_PERMS){boolean ok=true;for(int r:result)if(r!=android.content.pm.PackageManager.PERMISSION_GRANTED){ok=false;break;}if(ok)doAcceptCall();}
    }
    private View findViewByTag(String tag){return ((ViewGroup)rootLayout).findViewWithTag(tag);}

    private void declineCall(){
        stopRinging();if(cm!=null)cm.endCall(true,CallManager.END_DECLINED);
        finishCall();
    }
    private void hangUp(){
        stopRinging();stopOutgoingTone();if(cm!=null)cm.endCall(true);
        finishCall();
    }
    private void finishCall(){
        finishing=true;
        if(stateLabel!=null)stateLabel.setText("Chiamata terminata");
        timer.postDelayed(()->{releaseVideo();finish();},1500);
    }

    private void setupVideo(){
        if(cm==null)return;
        try{
            if(!remoteInited&&remoteView!=null){remoteView.init(cm.egl().getEglBaseContext(),null);remoteView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);remoteInited=true;}
        }catch(Exception ignored){}
        try{
            if(!localInited&&localView!=null){localView.init(cm.egl().getEglBaseContext(),null);localView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);localView.setZOrderMediaOverlay(true);localView.setMirror(true);localInited=true;}
        }catch(Exception ignored){}
        VideoTrack local=cm.getLocalVideoTrack();
        if(local!=null&&cm.videoEnabled){localView.setVisibility(View.VISIBLE);local.addSink(localView);}
        else localView.setVisibility(View.GONE);
    }

    void onRemoteStream(MediaStream stream){
        runOnUiThread(()->{
            if(stream.videoTracks.size()>0){
                showRemoteVideo(stream.videoTracks.get(0));
            }
        });
    }

    void onRemoteVideo(VideoTrack track){
        runOnUiThread(()->showRemoteVideo(track));
    }

    private void showRemoteVideo(VideoTrack track){
        if(remoteView==null)return;
        try{if(!remoteInited&&cm!=null){remoteView.init(cm.egl().getEglBaseContext(),null);remoteView.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL);remoteInited=true;}}catch(Exception ignored){}
        remoteView.setVisibility(View.VISIBLE);
        track.addSink(remoteView);
        if(avatarView!=null)avatarView.setVisibility(View.GONE);
    }

    private void updateProximity(){
        if(proximityLock==null)return;
        boolean inCall=cm!=null&&(cm.state==CallManager.RINGING_IN||cm.state==CallManager.RINGING_OUT||cm.state==CallManager.ACTIVE);
        boolean need=inCall&&!cm.speaker&&!cm.videoEnabled;
        if(need&&!proximityLock.isHeld())proximityLock.acquire();
        else if(!need&&proximityLock.isHeld())proximityLock.release();
    }

    private final Runnable timerTick=new Runnable(){public void run(){
        if(cm!=null&&cm.state==CallManager.ACTIVE&&timerLabel!=null){
            long secs=(System.currentTimeMillis()-cm.startTime)/1000;
            timerLabel.setText(String.format(java.util.Locale.US,"%02d:%02d",secs/60,secs%60));
            timer.postDelayed(this,1000);
        }
    }};

    void updateUI(){
        if(finishing||cm==null)return;
        int state=cm.state;
        if(state==CallManager.RINGING_OUT){stateLabel.setText("Squilla…");updateProximity();}
        else if(state==CallManager.RINGING_IN){stateLabel.setText("Chiamata in arrivo…");updateProximity();}
        else if(state==CallManager.ACTIVE){
            stateLabel.setText(cm.videoEnabled?"Videochiamata in corso":"In chiamata");
            stopRinging();stopOutgoingTone();
            timer.removeCallbacks(timerTick);timer.post(timerTick);
            setupVideo();buildControls();updateProximity();
        }else if(state==CallManager.ENDED&&!finishing){finishCall();}
    }

    private void startRinging(){
        try{
            Uri ringtoneUri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            ringtone=RingtoneManager.getRingtone(this,ringtoneUri);
            if(ringtone!=null){
                if(Build.VERSION.SDK_INT>=28)ringtone.setLooping(true);
                ringtone.play();
            }
        }catch(Exception ignored){}
        try{
            vibrator=(Vibrator)getSystemService(VIBRATOR_SERVICE);
            if(vibrator!=null)vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,500,300,500},0));
        }catch(Exception ignored){}
    }
    private void stopRinging(){
        if(ringtone!=null){try{ringtone.stop();}catch(Exception ignored){}ringtone=null;}
        if(vibrator!=null){try{vibrator.cancel();}catch(Exception ignored){}vibrator=null;}
    }

    private android.media.ToneGenerator outTone;
    private void startOutgoingTone(){
        try{
            outTone=new android.media.ToneGenerator(AudioManager.STREAM_VOICE_CALL,50);
            outTone.startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE);
        }catch(Exception ignored){}
    }
    private void stopOutgoingTone(){
        if(outTone!=null){try{outTone.stopTone();outTone.release();}catch(Exception ignored){}outTone=null;}
    }

    private void releaseVideo(){
        if(localView!=null){try{localView.release();}catch(Exception ignored){}localView=null;}
        if(remoteView!=null){try{remoteView.release();}catch(Exception ignored){}remoteView=null;}
    }

    @Override protected void onDestroy(){
        if(proximityLock!=null&&proximityLock.isHeld())proximityLock.release();
        timer.removeCallbacks(timerTick);stopRinging();stopOutgoingTone();releaseVideo();
        if(runtime!=null&&runtime.activeCallActivity==this)runtime.activeCallActivity=null;
        super.onDestroy();
    }
    @Override public void onBackPressed(){
        // don't allow back during active call
        if(cm!=null&&(cm.state==CallManager.ACTIVE||cm.state==CallManager.RINGING_OUT))return;
        if(cm!=null&&cm.state==CallManager.RINGING_IN){declineCall();return;}
        super.onBackPressed();
    }

    // ---- Notification for incoming calls ----
    static void showCallNotification(Context ctx,String contactName,String contactCode,boolean video){
        NotificationManager nm=ctx.getSystemService(NotificationManager.class);
        nm.deleteNotificationChannel("veylo_call_v1");
        NotificationChannel ch=new NotificationChannel(CALL_CHANNEL,"Chiamate in arrivo",NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Chiamate vocali e video in arrivo");ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.setSound(android.provider.Settings.System.DEFAULT_RINGTONE_URI,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        ch.setVibrationPattern(new long[]{0,500,300,500});ch.enableVibration(true);
        nm.createNotificationChannel(ch);
        Intent full=new Intent(ctx,CallActivity.class);full.putExtra(EXTRA_CONTACT,contactCode);full.putExtra(EXTRA_VIDEO,video);full.putExtra(EXTRA_INCOMING,true);
        full.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent fullPi=PendingIntent.getActivity(ctx,201,full,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Intent answerI=new Intent(ctx,CallActivity.class);answerI.putExtra(EXTRA_CONTACT,contactCode);answerI.putExtra(EXTRA_VIDEO,video);answerI.putExtra(EXTRA_INCOMING,true);answerI.setAction("ANSWER");
        answerI.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent answerPi=PendingIntent.getActivity(ctx,203,answerI,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Intent decline=new Intent(ctx,CallActivity.class);decline.setAction("DECLINE");decline.putExtra(EXTRA_CONTACT,contactCode);
        decline.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent declinePi=PendingIntent.getActivity(ctx,202,decline,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Person caller=new Person.Builder().setName(contactName).setImportant(true).build();
        Notification.Builder b=new Notification.Builder(ctx,CALL_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(fullPi,true)
            .setContentIntent(fullPi)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC);
        if(Build.VERSION.SDK_INT>=31){
            b.setStyle(Notification.CallStyle.forIncomingCall(caller,declinePi,answerPi));
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }else{
            b.setContentTitle(video?"Videochiamata in arrivo":"Chiamata in arrivo")
             .setContentText(contactName)
             .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Rifiuta",declinePi).build())
             .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_call,"Rispondi",answerPi).build());
        }
        nm.notify(CALL_NOTIFICATION_ID,b.build());
    }
    static void cancelCallNotification(Context ctx){
        try{ctx.getSystemService(NotificationManager.class).cancel(CALL_NOTIFICATION_ID);}catch(Exception ignored){}
    }
    private void cancelCallNotification(){cancelCallNotification(this);}

    // helpers
    private int dp(float v){return(int)(v*getResources().getDisplayMetrics().density+.5f);}
    private TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;}
    private void gap(LinearLayout p,int dp){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(-1,dp(dp)));}
    private void gap2(LinearLayout p,int dp){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(dp(dp),-2));}
    private void loadContactAvatar(){
        ChatStore.Contact c=contactCode!=null?runtime.store.find(contactCode):null;
        if(c==null||c.avatar.isEmpty())return;
        try{
            BlobStore.Meta m=new BlobStore.Meta(c.avatar,c.avatarSize,c.avatarHash);
            new Thread(()->{
                try{
                    byte[]bytes=runtime.blobs.small(m,FileWire.AVATAR_LIMIT);
                    Bitmap bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                    java.util.Arrays.fill(bytes,(byte)0);
                    if(bmp!=null)runOnUiThread(()->{if(!isFinishing())avatarView.setImageBitmap(bmp);});
                }catch(Exception|OutOfMemoryError ignored){}
            }).start();
        }catch(Exception ignored){}
    }
    private Bitmap createAvatar(String name){
        int size=96;Bitmap bmp=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas cv=new Canvas(bmp);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF5B8DEF);cv.drawCircle(size/2f,size/2f,size/2f,paint);
        if(name!=null&&!name.isEmpty()){
            paint.setColor(Color.WHITE);paint.setTextSize(36);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(Typeface.DEFAULT_BOLD);
            Paint.FontMetrics fm=paint.getFontMetrics();
            cv.drawText(name.substring(0,1).toUpperCase(),size/2f,size/2f-(fm.ascent+fm.descent)/2f,paint);
        }
        return bmp;
    }
}
