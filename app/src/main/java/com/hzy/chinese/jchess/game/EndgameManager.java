package com.hzy.chinese.jchess.game;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

public class EndgameManager {
    private static final String TAG = "EndgameManager";
    private static final String ENDGAMES_FILE = "endgames.dat";
    
    private List<Endgame> mEndgameList;
    private Context mContext;
    
    public static class Endgame {
        public int level;
        public String fen;
        public int difficulty;
        
        public Endgame(int level, String fen, int difficulty) {
            this.level = level;
            this.fen = fen;
            this.difficulty = difficulty;
        }
    }
    
    public EndgameManager(Context context) {
        mContext = context;
        mEndgameList = new ArrayList<>();
        loadEndgames();
    }
    
    private void loadEndgames() {
        try {
            InputStream is = mContext.getAssets().open(ENDGAMES_FILE);
            BufferedReader reader = new BufferedReader(new InputStreamReader(is));
            String line;
            
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                
                String[] parts = line.split("\\|");
                if (parts.length == 3) {
                    try {
                        int level = Integer.parseInt(parts[0]);
                        String fen = parts[1];
                        int difficulty = Integer.parseInt(parts[2]);
                        
                        Endgame endgame = new Endgame(level, fen, difficulty);
                        mEndgameList.add(endgame);
                    } catch (NumberFormatException e) {
                        Log.e(TAG, "Invalid number format: " + line, e);
                    }
                } else {
                    Log.e(TAG, "Invalid line format: " + line);
                }
            }
            
            reader.close();
            is.close();
        } catch (IOException e) {
            Log.e(TAG, "Failed to load endgames: " + e.getMessage(), e);
        }
    }
    
    public Endgame getEndgame(int level) {
        for (Endgame endgame : mEndgameList) {
            if (endgame.level == level) {
                return endgame;
            }
        }
        return null;
    }
    
    public int getMaxLevel() {
        return mEndgameList.size();
    }
    
    public List<Endgame> getAllEndgames() {
        return mEndgameList;
    }
}