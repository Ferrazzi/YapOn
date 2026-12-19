package com.ferra.directchat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Original YapOn message composer. One stable EditText, a morphing action
 * and an entirely local emoji tray; no network or new keyboard permissions. */
final class DynamicComposer extends LinearLayout {
    interface Actions {
        void send();void attachments();void audio();void video();void cancelRecording();void sendRecording();
        void typing(boolean active);void mediaMode(boolean video);void geometryChanged();
    }
    final EditText editor;
    private final Actions actions;private final Handler timer=new Handler(Looper.getMainLooper());
    private final int surface,ink,muted,edge,accent,fill,secondary,danger;
    private final boolean night;private final List<String> recents;
    private final LinearLayout draftRow, recordingRow, emojiTray;
    private final SlideIcon primary,emoji;private final Glyph clip;
    private final TextView recordingClock,recordingDot;
    private ValueAnimator clipMotion, panelMotion;private boolean emojiOpen,video,recording,disposed;private long recordingStart;
    private ComposerPolicy.Mode mode;
    private int category=1;private LinearLayout emojiRows;private ScrollView emojiScroll;
    private static final String[] CATEGORIES={"Recenti","Faccine","Gesti","Cuori","Animali","Oggetti","Luoghi","Simboli"};
    private static final String[][] EMOJIS={
        {},
        {"😀","😃","😄","😁","😆","😅","😂","🤣","🙂","🙃","😉","😊","😇","🥰","😍","🤩","😘","😗","😙","😚","😋","😛","😜","🤪","😝","🤗","🤭","🫣","🤫","🤔","🫡","🤐","🤨","😐","😑","😶","😏","😒","🙄","😬","😮","😲","😳","🥺","🥹","😟","😕","🙁","☹️","😢","😭","😤","😠","😡","🤬","😱","😨","😰","😥","😓","😴","😪","🤤","😎","🤓","🥸","🥳","🤯","😵‍💫","🤒","🤕","🤢","🤧","🥵","🥶","🤡","👻","💀","🤖","😺","😸","😻","🙀"},
        {"👋","🤚","✋","🖐️","🖖","👌","🤌","🤏","✌️","🤞","🤟","🤘","🤙","👈","👉","👆","👇","☝️","👍","👎","✊","👊","🤛","🤜","👏","🙌","👐","🤲","🤝","🙏","✍️","💪","🫶","🫰","👀","🙈","🙉","🙊","🤷","🙋","🙌","💅"},
        {"❤️","🩷","🧡","💛","💚","🩵","💙","💜","🤎","🖤","🩶","🤍","💔","❤️‍🔥","❤️‍🩹","💕","💞","💓","💗","💖","💘","💝","💟","♥️","💋","🌹","🌷","🌻","🌺","🎁","💐","✨"},
        {"🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🐔","🐧","🐦","🐤","🦆","🦉","🦋","🐝","🐞","🐢","🐠","🐬","🐳","🦈","🌿","🍀","🌱","🌴","🌵","🌲","🌈","☀️","🌙","⭐","🌧️"},
        {"⚽","🏀","🎾","🏆","🎮","🕹️","🎲","🎯","🎵","🎶","🎸","🎤","🎧","📱","💻","⌚","📷","🎥","📺","🔑","🔒","💡","🔦","🔋","🧰","🔧","⚙️","💬","📚","📝","📎","📌","✉️","🍕","🍔","🍟","🍦","🍰","☕","🍎","🍓","🥐","🍝"},
        {"🚗","🚕","🚌","🚓","🚑","🏎️","🚲","🛵","🏍️","🚂","🚆","🚁","✈️","🚀","🚢","🏠","🏡","🏢","🏰","🗽","🗼","🏖️","🏔️","⛰️","🏕️","⛺","🌋","🌅","🌃","🌍","🗺️","📍"},
        {"✅","❎","❌","⭕","❗","❓","⚠️","🚫","💯","🔥","⭐","✨","💥","🎉","🎊","♻️","➕","➖","➗","✖️","♾️","🔴","🟠","🟡","🟢","🔵","🟣","⚫","⚪","⬆️","⬇️","⬅️","➡️","🏁","🇮🇹","🇪🇺"}
    };

    DynamicComposer(Context c,boolean night,int surface,int ink,int muted,int edge,int accent,int fill,int secondary,int danger,int background,
                    String draft,boolean video,List<String> recents,Actions actions){
        super(c);this.night=night;this.surface=surface;this.ink=ink;this.muted=muted;this.edge=edge;this.accent=accent;this.fill=fill;this.secondary=secondary;this.danger=danger;this.video=video;this.recents=recents;this.actions=actions;
        setOrientation(VERTICAL);setBackgroundColor(background);
        LinearLayout bar=row();bar.setGravity(Gravity.BOTTOM);bar.setPadding(dp(10),dp(6),dp(10),dp(8));bar.setClipChildren(false);
        FrameLayout input=new FrameLayout(c);input.setBackground(round(surface,edge,22));bar.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        draftRow=row();draftRow.setGravity(Gravity.BOTTOM);draftRow.setPadding(dp(3),dp(2),dp(3),dp(2));input.addView(draftRow,new FrameLayout.LayoutParams(-1,-2));
        emoji=new SlideIcon("compose_emoji",accent,secondary,15);emoji.setContentDescription("Apri emoji");emoji.setTooltipText("Emoji");emoji.setOnClickListener(v->toggleEmoji());
        LinearLayout.LayoutParams e=new LinearLayout.LayoutParams(dp(42),dp(42));e.gravity=Gravity.BOTTOM;e.setMargins(dp(2),0,dp(4),dp(2));draftRow.addView(emoji,e);
        editor=new EditText(c);editor.setTextColor(ink);editor.setHintTextColor(muted);editor.setTextSize(15.5f);editor.setHint("Scrivi un messaggio");editor.setBackgroundColor(Color.TRANSPARENT);editor.setPadding(dp(2),dp(12),dp(2),dp(10));editor.setMaxLines(5);editor.setMinHeight(dp(48));editor.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editor.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);editor.setText(draft);editor.setSelection(editor.length());draftRow.addView(editor,new LinearLayout.LayoutParams(0,-2,1));
        clip=new Glyph(c,"compose_attach",muted);clip.setBackground(ripple(Color.TRANSPARENT,14));clip.setContentDescription("Aggiungi alla chat");clip.setTooltipText("Allegati");clip.setOnClickListener(v->{closeEmoji(false);actions.attachments();});
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(46),dp(48));cp.gravity=Gravity.BOTTOM;draftRow.addView(clip,cp);
        recordingRow=row();recordingRow.setPadding(dp(8),dp(3),dp(7),dp(3));recordingRow.setMinimumHeight(dp(52));recordingRow.setVisibility(GONE);input.addView(recordingRow,new FrameLayout.LayoutParams(-1,-2));
        recordingDot=text("●",18,danger,true);recordingRow.addView(recordingDot,new LinearLayout.LayoutParams(dp(24),dp(44)));
        recordingClock=text("00:00",16,ink,true);recordingClock.setFontFeatureSettings("tnum");recordingRow.addView(recordingClock,new LinearLayout.LayoutParams(0,dp(44),1));
        TextView cancel=text("Annulla",14,danger,true);cancel.setBackground(ripple(secondary,14));cancel.setContentDescription("Annulla registrazione");cancel.setPadding(dp(12),0,dp(12),0);cancel.setOnClickListener(v->actions.cancelRecording());recordingRow.addView(cancel,new LinearLayout.LayoutParams(-2,dp(42)));
        primary=new SlideIcon("compose_mic",Color.WHITE,fill,18);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(52),dp(52));pp.setMargins(dp(8),0,0,dp(1));bar.addView(primary,pp);
        primary.setOnClickListener(v->primaryClick());primary.setOnLongClickListener(v->primaryHold());
        addView(bar,new LinearLayout.LayoutParams(-1,-2));
        emojiTray=new LinearLayout(c);emojiTray.setOrientation(VERTICAL);emojiTray.setBackground(round(surface,edge,18));emojiTray.setVisibility(GONE);emojiTray.setClipChildren(true);addView(emojiTray,new LinearLayout.LayoutParams(-1,0));
        editor.setOnClickListener(v->{if(emojiOpen)closeEmoji(true);});
        editor.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int count,int after){}public void onTextChanged(CharSequence t,int a,int before,int count){if(disposed)return;update(true);actions.typing(ComposerPolicy.hasText(t));}public void afterTextChanged(Editable e){}});
        update(false);
    }

    private int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
    private LinearLayout row(){LinearLayout r=new LinearLayout(getContext());r.setOrientation(HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private TextView text(String value,float size,int color,boolean bold){TextView t=new TextView(getContext());t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,android.graphics.Typeface.BOLD);t.setGravity(Gravity.CENTER);return t;}
    private GradientDrawable round(int color,int border,int radius){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));if(border!=Color.TRANSPARENT)b.setStroke(dp(1),border);return b;}
    private RippleDrawable ripple(int bg,int radius){return new RippleDrawable(ColorStateList.valueOf(night?0x33FFFFFF:0x20007D81),round(bg,Color.TRANSPARENT,radius),round(Color.WHITE,Color.TRANSPARENT,radius));}
    private static boolean animateEnabled(){return ValueAnimator.areAnimatorsEnabled();}
    private void update(boolean animated){
        ComposerPolicy.Mode next=ComposerPolicy.primary(editor.getText(),video,recording);
        if(next==mode)return;mode=next;
        primary.icon(ComposerPolicy.glyph(next),animated);
        boolean send=next==ComposerPolicy.Mode.SEND,rec=next==ComposerPolicy.Mode.RECORDING;
        primary.setContentDescription(rec?"Invia registrazione":send?"Invia messaggio":video?"Video: tieni premuto per registrare, tocca per audio":"Audio: tieni premuto per registrare, tocca per video");
        primary.setTooltipText(rec?"Invia vocale":send?"Invia":video?"Tieni premuto per il video":"Tieni premuto per il vocale");
        primary.setLongClickable(!rec&&!send);
        setAttachment(ComposerPolicy.attachment(next),animated);
    }
    private void setAttachment(boolean show,boolean animated){
        if(clipMotion!=null){clipMotion.cancel();clipMotion=null;}
        clip.setEnabled(show);clip.setImportantForAccessibility(show?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO);
        int start=clip.getLayoutParams().width,end=show?dp(46):0;
        if(show)clip.setVisibility(VISIBLE);
        if(!animated||!animateEnabled()||start==end){clipWidth(end);clip.setVisibility(show?VISIBLE:GONE);return;}
        clipMotion=ValueAnimator.ofInt(start,end);clipMotion.setDuration(190);clipMotion.setInterpolator(new DecelerateInterpolator());clipMotion.addUpdateListener(v->clipWidth((Integer)v.getAnimatedValue()));clipMotion.start();
    }
    private void clipWidth(int width){
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)clip.getLayoutParams();p.width=width;clip.setLayoutParams(p);float amount=Math.min(1f,width/(float)dp(46));clip.setAlpha(amount);clip.setScaleX(.7f+.3f*amount);clip.setScaleY(.7f+.3f*amount);
        // Keep zero-width view laid out only while transition is running.
        clip.setVisibility(width==0?GONE:VISIBLE);
    }
    private void primaryClick(){
        if(disposed)return;
        switch(mode){
            case SEND:actions.send();return;
            case RECORDING:actions.sendRecording();return;
            default:video=!video;actions.mediaMode(video);update(true);
                Toast.makeText(getContext(),video?"Video · tieni premuto per aprire la videocamera":"Audio · tieni premuto per registrare",Toast.LENGTH_SHORT).show();
        }
    }
    private boolean primaryHold(){
        if(disposed||mode==ComposerPolicy.Mode.SEND||mode==ComposerPolicy.Mode.RECORDING)return false;
        closeEmoji(false);hideKeyboard();
        if(video)actions.video();else actions.audio();return true;
    }
    private InputMethodManager ime(){return (InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE);}
    private void hideKeyboard(){try{ime().hideSoftInputFromWindow(editor.getWindowToken(),0);}catch(Exception ignored){}}
    private boolean imeVisible(){
        if(Build.VERSION.SDK_INT>=30){WindowInsets insets=getRootWindowInsets();if(insets!=null)return insets.isVisible(WindowInsets.Type.ime());}
        Rect r=new Rect();getWindowVisibleDisplayFrame(r);return getRootView().getHeight()-r.bottom>dp(120);
    }
    boolean isEmojiOpen(){return emojiOpen;}
    void toggleEmoji(){if(recording)return;if(emojiOpen)closeEmoji(true);else openEmoji();}
    private void openEmoji(){
        if(disposed||emojiOpen)return;
        emojiOpen=true;editor.setShowSoftInputOnFocus(false);editor.requestFocus();hideKeyboard();emoji.icon("compose_keyboard",true);emoji.setContentDescription("Mostra tastiera");emoji.setTooltipText("Tastiera");
        category=recents.isEmpty()?1:0;buildEmojiTray();
        waitForIme(SystemClock.elapsedRealtime()+850);
    }
    private void waitForIme(long deadline){
        if(disposed||!emojiOpen)return;
        if(imeVisible()){if(SystemClock.elapsedRealtime()<deadline){timer.postDelayed(()->waitForIme(deadline),45);return;}closeEmoji(false);return;}
        int max=Math.max(dp(120),getRootView().getHeight()/2);int height=Math.min(dp(280),max);
        emojiTray.setVisibility(VISIBLE);panelHeight(height,true);actions.geometryChanged();
    }
    void closeEmoji(boolean keyboard){
        if(!emojiOpen)return;emojiOpen=false;if(panelMotion!=null){panelMotion.cancel();panelMotion=null;}emojiTray.setVisibility(GONE);emojiTray.getLayoutParams().height=0;emojiTray.requestLayout();editor.setShowSoftInputOnFocus(true);emoji.icon("compose_emoji",true);emoji.setContentDescription("Apri emoji");emoji.setTooltipText("Emoji");
        if(keyboard&&!disposed){editor.requestFocus();editor.post(()->{if(!disposed&&!emojiOpen)ime().showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT);});}actions.geometryChanged();
    }
    private void panelHeight(int end,boolean animated){
        if(panelMotion!=null)panelMotion.cancel();int start=Math.max(0,emojiTray.getLayoutParams().height);
        if(!animated||!animateEnabled()){emojiTray.getLayoutParams().height=end;emojiTray.requestLayout();return;}
        panelMotion=ValueAnimator.ofInt(start,end);panelMotion.setDuration(210);panelMotion.setInterpolator(new DecelerateInterpolator());panelMotion.addUpdateListener(v->{emojiTray.getLayoutParams().height=(Integer)v.getAnimatedValue();emojiTray.requestLayout();});panelMotion.start();
    }
    private void buildEmojiTray(){
        emojiTray.removeAllViews();emojiTray.setPadding(dp(8),dp(6),dp(8),dp(5));
        LinearLayout top=row();HorizontalScrollView tabs=new HorizontalScrollView(getContext());tabs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=row();chips.setPadding(0,0,dp(3),0);
        for(int i=0;i<CATEGORIES.length;i++){final int index=i;if(i==0&&recents.isEmpty())continue;TextView chip=text(CATEGORIES[i],12,category==i?accent:muted,category==i);chip.setPadding(dp(12),0,dp(12),0);chip.setBackground(ripple(category==i?secondary:Color.TRANSPARENT,12));chip.setContentDescription("Emoji "+CATEGORIES[i]);chip.setSelected(category==i);chip.setOnClickListener(v->{category=index;buildEmojiTray();});LinearLayout.LayoutParams x=new LinearLayout.LayoutParams(-2,dp(40));x.setMargins(dp(2),0,dp(2),0);chips.addView(chip,x);}
        tabs.addView(chips);top.addView(tabs,new LinearLayout.LayoutParams(0,dp(44),1));if(category>1)tabs.post(()->tabs.smoothScrollTo(Math.min(chips.getWidth(),dp(category*68)),0));
        Glyph del=new Glyph(getContext(),"compose_delete",accent);del.setBackground(ripple(secondary,12));del.setContentDescription("Cancella carattere");del.setTooltipText("Cancella");del.setOnClickListener(v->backspace());top.addView(del,new LinearLayout.LayoutParams(dp(43),dp(40)));emojiTray.addView(top,new LinearLayout.LayoutParams(-1,dp(46)));
        emojiScroll=new ScrollView(getContext());emojiRows=new LinearLayout(getContext());emojiRows.setOrientation(VERTICAL);emojiRows.setPadding(dp(3),dp(3),dp(3),dp(6));emojiScroll.addView(emojiRows,new ScrollView.LayoutParams(-1,-2));emojiTray.addView(emojiScroll,new LinearLayout.LayoutParams(-1,0,1));fillEmoji();
    }
    private void fillEmoji(){
        emojiRows.removeAllViews();String[] values=category==0?recents.toArray(new String[0]):EMOJIS[category];int columns=Math.max(4,Math.min(10,getResources().getDisplayMetrics().widthPixels/dp(48)));
        for(int i=0;i<values.length;i+=columns){LinearLayout r=row();for(int j=0;j<columns;j++){
            if(i+j>=values.length){r.addView(new View(getContext()),new LinearLayout.LayoutParams(0,dp(47),1));continue;}
            String value=values[i+j];TextView cell=text(value,26,ink,false);cell.setBackground(ripple(Color.TRANSPARENT,12));cell.setContentDescription(value);cell.setOnClickListener(v->insertEmoji(value));r.addView(cell,new LinearLayout.LayoutParams(0,dp(47),1));
        }emojiRows.addView(r,new LinearLayout.LayoutParams(-1,-2));}
    }
    private void insertEmoji(String value){
        if(disposed||recording)return;int a=editor.getSelectionStart(),b=editor.getSelectionEnd(),length=editor.length();if(a<0||b<0){a=b=length;}int start=Math.min(a,b),end=Math.max(a,b);
        editor.getText().replace(start,end,value);editor.setSelection(Math.min(editor.length(),start+value.length()));
        recents.remove(value);recents.add(0,value);while(recents.size()>32)recents.remove(recents.size()-1);
        editor.requestFocus();
    }
    private void backspace(){
        if(disposed||recording)return;Editable text=editor.getText();int a=editor.getSelectionStart(),b=editor.getSelectionEnd();if(a<0||b<0){a=b=text.length();}int start=Math.min(a,b),end=Math.max(a,b);if(start==end&&start>0){android.icu.text.BreakIterator iterator=android.icu.text.BreakIterator.getCharacterInstance(Locale.ROOT);iterator.setText(text.toString());int prior=iterator.preceding(start);start=prior==android.icu.text.BreakIterator.DONE?0:prior;}if(start<end){text.delete(start,end);editor.setSelection(start);}
    }
    void recording(boolean enabled,long start){
        if(recording==enabled&&(!enabled||recordingStart==start))return;recording=enabled;recordingStart=start;timer.removeCallbacks(recordTick);
        if(enabled){closeEmoji(false);hideKeyboard();draftRow.setVisibility(GONE);recordingRow.setVisibility(VISIBLE);actions.typing(false);timer.post(recordTick);}
        else{recordingDot.setAlpha(1);recordingRow.setVisibility(GONE);draftRow.setVisibility(VISIBLE);}
        update(true);actions.geometryChanged();
    }
    private final Runnable recordTick=new Runnable(){public void run(){
        if(disposed||!recording)return;long elapsed=Math.max(0,SystemClock.elapsedRealtime()-recordingStart),seconds=elapsed/1000;recordingClock.setText(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60));
        recordingDot.setAlpha(animateEnabled()?(float)(.65+.35*Math.cos(elapsed/240.0)):1f);timer.postDelayed(this,150);
    }};
    void dispose(){
        disposed=true;emojiOpen=false;timer.removeCallbacksAndMessages(null);if(clipMotion!=null)clipMotion.cancel();if(panelMotion!=null)panelMotion.cancel();primary.stop();emoji.stop();
    }
    /** Two-glyph crossfade and scale, with no view replacement of the editor. */
    private final class SlideIcon extends FrameLayout{
        private Glyph glyph;private String kind;private Glyph outgoing;
        SlideIcon(String kind,int color,int bg,int radius){super(DynamicComposer.this.getContext());this.kind=kind;this.color=color;setBackground(ripple(bg,radius));setClipChildren(false);setClickable(true);setFocusable(true);glyph=new Glyph(getContext(),kind,color);glyph.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);addView(glyph,new LayoutParams(-1,-1));}
        private final int color;
        void stop(){if(outgoing!=null){outgoing.animate().withEndAction(null).cancel();removeView(outgoing);outgoing=null;}glyph.animate().withEndAction(null).cancel();glyph.setAlpha(1);glyph.setScaleX(1);glyph.setScaleY(1);glyph.setRotation(0);}
        void icon(String next,boolean animated){
            if(kind.equals(next))return;stop();kind=next;
            if(!animated||!animateEnabled()){glyph.setKind(next);return;}
            Glyph old=glyph;outgoing=old;Glyph fresh=new Glyph(getContext(),next,color);glyph=fresh;fresh.setAlpha(0);fresh.setScaleX(.72f);fresh.setScaleY(.72f);fresh.setRotation(-12);fresh.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);addView(fresh,new LayoutParams(-1,-1));
            old.animate().alpha(0).scaleX(.73f).scaleY(.73f).rotation(12).setDuration(150).withEndAction(()->{removeView(old);if(outgoing==old)outgoing=null;}).start();
            fresh.animate().alpha(1).scaleX(1).scaleY(1).rotation(0).setDuration(205).setInterpolator(new DecelerateInterpolator()).start();
        }
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
    }
}
