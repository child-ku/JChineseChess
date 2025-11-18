package com.hzy.chinese.jchess.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.preference.PreferenceManager;

import com.hzy.chinese.jchess.R;

import java.io.IOException;

public class MusicManager {
    private static MusicManager sInstance;
    private MediaPlayer mMediaPlayer;
    private boolean mMusicEnable;
    private Context mContext;
    
    private MusicManager(Context context) {
        mContext = context.getApplicationContext();
        initMusicPlayer();
        loadMusicConfig();
    }
    
    public static synchronized MusicManager getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new MusicManager(context);
        }
        return sInstance;
    }
    
    private void initMusicPlayer() {
        // mMediaPlayer = MediaPlayer.create(mContext, R.raw.bg_music);
        // if (mMediaPlayer != null) {
        //     mMediaPlayer.setLooping(true); // 循环播放
        //     mMediaPlayer.setVolume(0.5f, 0.5f); // 设置音量
        // }
    }
    
    private void loadMusicConfig() {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(mContext);
        mMusicEnable = preferences.getBoolean(mContext.getString(R.string.pref_music_key), true);
    }
    
    public void startMusic() {
        // if (mMediaPlayer != null && !mMediaPlayer.isPlaying() && mMusicEnable) {
        //     try {
        //         mMediaPlayer.start();
        //     } catch (IllegalStateException e) {
        //         e.printStackTrace();
        //     }
        // }
    }
    
    public void pauseMusic() {
        // if (mMediaPlayer != null && mMediaPlayer.isPlaying()) {
        //     try {
        //         mMediaPlayer.pause();
        //     } catch (IllegalStateException e) {
        //         e.printStackTrace();
        //     }
        // }
    }
    
    public void stopMusic() {
        // if (mMediaPlayer != null) {
        //     try {
        //         mMediaPlayer.stop();
        //         mMediaPlayer.prepare();
        //     } catch (IOException | IllegalStateException e) {
        //         e.printStackTrace();
        //     }
        // }
    }
    
    public void setMusicEnable(boolean enable) {
        mMusicEnable = enable;
        if (enable) {
            startMusic();
        } else {
            pauseMusic();
        }
        // Save to preference
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(mContext);
        preferences.edit().putBoolean(mContext.getString(R.string.pref_music_key), enable).apply();
    }
    
    public boolean isMusicEnable() {
        return mMusicEnable;
    }
    
    public void release() {
        if (mMediaPlayer != null) {
            mMediaPlayer.release();
            mMediaPlayer = null;
        }
    }
}