package com.hzy.chinese.jchess.activity;

import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Build;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.blankj.utilcode.util.SnackbarUtils;
import com.blankj.utilcode.util.StringUtils;
import com.hzy.chinese.jchess.R;
import com.hzy.chinese.jchess.game.EndgameManager;
import com.hzy.chinese.jchess.game.GameConfig;
import com.hzy.chinese.jchess.game.GameLogic;
import com.hzy.chinese.jchess.game.IGameCallback;
import com.hzy.chinese.jchess.game.MusicManager;
import com.hzy.chinese.jchess.view.GameBoardView;

import butterknife.BindView;
import butterknife.ButterKnife;

public class EndgameActivity extends AppCompatActivity
        implements IGameCallback {
    
    private static final String EXTRA_ENDGAME_LEVEL = "extra_endgame_level";
    
    @BindView(R.id.game_board)
    GameBoardView mGameBoard;
    @BindView(R.id.game_progress)
    ProgressBar mGameProgress;
    @BindView(R.id.tv_level_info)
    TextView mTvLevelInfo;
    
    private SoundPool mSoundPool;
    private EndgameManager mEndgameManager;
    private GameLogic mGameLogic;
    private SharedPreferences mPreference;
    private boolean mSoundEnable;
    private int mCurrentLevel;
    private int mPieceStyle;
    private int mAILevel;
    private MusicManager mMusicManager;
    
    public static Intent newIntent(android.content.Context context, int level) {
        Intent intent = new Intent(context, EndgameActivity.class);
        intent.putExtra(EXTRA_ENDGAME_LEVEL, level);
        return intent;
    }
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_endgame);
        ButterKnife.bind(this);
        
        mPreference = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        loadDefaultConfig();
        
        mCurrentLevel = getIntent().getIntExtra(EXTRA_ENDGAME_LEVEL, 1);
        mEndgameManager = new EndgameManager(this);
        
        initSoundPool();
        initGameLogic();
        initMusicManager();
        updateLevelInfo();
    }
    
    private void updateLevelInfo() {
        mTvLevelInfo.setText(getString(R.string.endgame_level_info, mCurrentLevel));
    }
    
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_endgame_activity, menu);
        return super.onCreateOptionsMenu(menu);
    }
    
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case android.R.id.home:
                finish();
                return true;
            case R.id.endgame_menu_restart:
                restartCurrentLevel();
                return true;
            case R.id.endgame_menu_next:
                nextLevel();
                return true;
        }
        return super.onOptionsItemSelected(item);
    }
    
    private void restartCurrentLevel() {
        EndgameManager.Endgame endgame = mEndgameManager.getEndgame(mCurrentLevel);
        if (endgame != null) {
            mGameLogic.restart(false, endgame.fen);
            showMessage(getString(R.string.endgame_restarted));
        }
    }
    
    private void nextLevel() {
        int nextLevel = mCurrentLevel + 1;
        if (nextLevel <= mEndgameManager.getMaxLevel()) {
            mCurrentLevel = nextLevel;
            restartCurrentLevel();
            updateLevelInfo();
        } else {
            showMessage(getString(R.string.endgame_all_completed));
        }
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        loadDefaultConfig();
        mGameLogic.setLevel(mAILevel);
        mGameBoard.setPieceTheme(mPieceStyle);
        mGameBoard.invalidate();
        if (mMusicManager != null) {
            mMusicManager.startMusic();
        }
    }
    
    @Override
    protected void onPause() {
        super.onPause();
        if (mMusicManager != null) {
            mMusicManager.pauseMusic();
        }
    }
    
    @Override
    protected void onDestroy() {
        if (mSoundPool != null) {
            mSoundPool.release();
        }
        super.onDestroy();
    }
    
    private void loadDefaultConfig() {
        mSoundEnable = mPreference.getBoolean(getString(R.string.pref_sound_key), true);
        mPieceStyle = Integer.parseInt(mPreference.getString(getString(R.string.pref_piece_style_key), "0"));
        mAILevel = Integer.parseInt(mPreference.getString(getString(R.string.pref_level_key), "0"));
    }
    
    private void initSoundPool() {
        int poolSize = GameConfig.SOUND_RES_ARRAY.length;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            mSoundPool = new SoundPool.Builder().setMaxStreams(poolSize).build();
        } else {
            mSoundPool = new SoundPool(poolSize, AudioManager.STREAM_MUSIC, 0);
        }
        for (int res : GameConfig.SOUND_RES_ARRAY) {
            mSoundPool.load(this, res, 1);
        }
    }
    
    private void initMusicManager() {
        mMusicManager = MusicManager.getInstance(this);
        mMusicManager.startMusic();
    }
    
    private void initGameLogic() {
        mGameLogic = mGameBoard.getGameLogic();
        mGameLogic.setCallback(this);
        mGameLogic.setLevel(mAILevel);
        mGameBoard.setPieceTheme(mPieceStyle);
        
        // Load current endgame
        EndgameManager.Endgame endgame = mEndgameManager.getEndgame(mCurrentLevel);
        if (endgame != null) {
            mGameLogic.restart(false, endgame.fen);
        } else {
            showMessage(getString(R.string.endgame_not_found));
            finish();
        }
    }
    
    @Override
    public void postPlaySound(final int soundIndex) {
        if (mSoundPool != null && mSoundEnable) {
            mSoundPool.play(soundIndex, 1, 1, 0, 0, 1);
        }
    }
    
    @Override
    public void postShowMessage(final String message) {
        runOnUiThread(() -> showMessage(message));
    }
    
    private void showMessage(String message) {
        SnackbarUtils.with(mGameBoard).setDuration(SnackbarUtils.LENGTH_LONG)
                .setMessage(message).show();
    }
    
    @Override
    public void postShowMessage(int messageId) {
        postShowMessage(getString(messageId));
    }
    
    @Override
    public void postStartThink() {
        runOnUiThread(() -> mGameProgress.setVisibility(View.VISIBLE));
    }
    
    @Override
    public void postEndThink() {
        runOnUiThread(() -> mGameProgress.setVisibility(View.GONE));
    }
}