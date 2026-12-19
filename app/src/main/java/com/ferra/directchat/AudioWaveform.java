package com.ferra.directchat;

import android.media.*;
import android.os.SystemClock;
import java.nio.*;
import java.util.Arrays;

/** Real decoded PCM peaks, not pseudo-random decoration. Bounded offline decoding. */
final class AudioWaveform {
    static final int BARS=48;
    static final class Result {final int duration;final float[] peaks;Result(int d,float[] p){duration=d;peaks=p;}}
    static Result analyze(BlobStore blobs,BlobStore.Meta meta){
        MediaExtractor extractor=new MediaExtractor();MediaCodec codec=null;BlobMediaSource source=new BlobMediaSource(blobs,meta);int duration=0;
        try{
            extractor.setDataSource(source);MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){MediaFormat f=extractor.getTrackFormat(i);String type=f.getString(MediaFormat.KEY_MIME);if(type!=null&&type.startsWith("audio/")){format=f;extractor.selectTrack(i);break;}}
            if(format==null)return new Result(0,null);
            long us=format.containsKey(MediaFormat.KEY_DURATION)?format.getLong(MediaFormat.KEY_DURATION):0;
            duration=(int)Math.min(Integer.MAX_VALUE,Math.max(0,us/1000));
            // Voice recordings are max 5 min. For very long or unsupported files show a real timeline instead.
            if(us<=0||us>600_000_000L)return new Result(duration,null);
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));codec.configure(format,null,null,0);codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean inputEnd=false,outputEnd=false;float[] peaks=new float[BARS];
            int channels=1,rate=44100,encoding=AudioFormat.ENCODING_PCM_16BIT;long until=SystemClock.elapsedRealtime()+12000;
            while(!outputEnd&&!Thread.currentThread().isInterrupted()&&SystemClock.elapsedRealtime()<until){
                if(!inputEnd){int i=codec.dequeueInputBuffer(5000);if(i>=0){ByteBuffer b=codec.getInputBuffer(i);if(b==null)return new Result(duration,null);b.clear();int n=extractor.readSampleData(b,0);
                    if(n<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}
                    else{codec.queueInputBuffer(i,0,n,extractor.getSampleTime(),0);extractor.advance();}}}
                int i=codec.dequeueOutputBuffer(info,5000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat f=codec.getOutputFormat();channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;}
                else if(i>=0){
                    ByteBuffer b=codec.getOutputBuffer(i);if(b!=null&&info.size>0&&channels>0&&channels<=32&&rate>0){
                        b.position(info.offset);b.limit(info.offset+info.size);b.order(ByteOrder.nativeOrder());
                        int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:encoding==AudioFormat.ENCODING_PCM_16BIT?2:encoding==AudioFormat.ENCODING_PCM_8BIT?1:0;
                        if(bytes==0){codec.releaseOutputBuffer(i,false);return new Result(duration,null);}
                        int sample=0;while(b.remaining()>=bytes){
                            float value=bytes==4?Math.abs(b.getFloat()):bytes==2?Math.abs((int)b.getShort())/32768f:Math.abs((b.get()&255)-128)/128f;
                            long time=Math.max(0,info.presentationTimeUs+(sample/channels)*1_000_000L/rate);int bar=(int)Math.min(BARS-1,time*BARS/us);
                            if(Float.isFinite(value))peaks[bar]=Math.max(peaks[bar],Math.min(1f,value));sample++;
                        }
                    }
                    outputEnd=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;codec.releaseOutputBuffer(i,false);
                }
            }
            if(!outputEnd)return new Result(duration,null);
            float max=0;for(float p:peaks)max=Math.max(max,p);if(max>0)for(int i=0;i<peaks.length;i++)peaks[i]=(float)Math.sqrt(peaks[i]/max);
            return new Result(duration,peaks);
        }catch(Exception|LinkageError e){return new Result(duration,null);}
        finally{if(codec!=null){try{codec.stop();}catch(Exception ignored){}try{codec.release();}catch(Exception ignored){}}try{extractor.release();}catch(Exception ignored){}source.close();}
    }
}
