package com.hzy.chinese.jchess.game;


import com.hzy.chinese.jchess.R;
import com.hzy.chinese.jchess.xqwlight.Position;
import com.hzy.chinese.jchess.xqwlight.Search;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static com.hzy.chinese.jchess.game.GameConfig.RESP_CAPTURE;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_CAPTURE2;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_CHECK;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_CHECK2;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_CLICK;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_DRAW;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_ILLEGAL;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_LOSS;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_MOVE;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_MOVE2;
import static com.hzy.chinese.jchess.game.GameConfig.RESP_WIN;

public class GameLogic implements Runnable {

    private final ExecutorService mExecutor;
    private IGameView mGameView;
    private String currentFen;
    private int sqSelected, mvLast;
    private volatile boolean thinking = false;
    private boolean flipped = false;
    private int level = 0;
    private Position pos = new Position();
    private Search search = new Search(pos, 16);
    private Deque<String> mHistoryList = new ArrayDeque<>();
    private IGameCallback mGameCallback;
    private volatile boolean mDrawBoardFinish;

    // Timer variables
    private int gameTime = GameConfig.DEFAULT_GAME_TIME; // 局时（秒）
    private int moveTime = GameConfig.DEFAULT_MOVE_TIME; // 步时（秒）
    private int readTime = GameConfig.DEFAULT_READ_TIME; // 读秒（秒）
    private long redTimeLeft = gameTime * 1000; // 红方剩余时间
    private long blackTimeLeft = gameTime * 1000; // 黑方剩余时间
    private long currentPlayerTimeLeft = redTimeLeft; // 当前玩家剩余时间
    private boolean isRedTurn = true; // 当前是否红方回合
    private Timer timer;
    private TimerTask timerTask;

    public GameLogic(IGameView gameView) {
        this(gameView, null);
    }

    public GameLogic(IGameView gameView, IGameCallback callback) {
        mGameCallback = callback;
        mGameView = gameView;
        mExecutor = Executors.newSingleThreadExecutor();
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public void setTimerConfig(int gameTime, int moveTime, int readTime) {
        this.gameTime = gameTime;
        this.moveTime = moveTime;
        this.readTime = readTime;
        resetTimer();
    }

    public void setCallback(IGameCallback callback) {
        this.mGameCallback = callback;
    }

    public void drawGameBoard() {
        for (int x = Position.FILE_LEFT; x <= Position.FILE_RIGHT; x++) {
            for (int y = Position.RANK_TOP; y <= Position.RANK_BOTTOM; y++) {
                int sq = Position.COORD_XY(x, y);
                sq = (flipped ? Position.SQUARE_FLIP(sq) : sq);
                int xx = x - Position.FILE_LEFT;
                int yy = y - Position.RANK_TOP;
                int pc = pos.squares[sq];
                if (pc > 0) {
                    mGameView.drawPiece(pc, xx, yy);
                }
                if (sq == sqSelected || sq == Position.SRC(mvLast) ||
                        sq == Position.DST(mvLast)) {
                    mGameView.drawSelected(xx, yy);
                }
            }
        }
        mDrawBoardFinish = true;
    }

    public String getCurrentFen() {
        return currentFen;
    }

    public void restart() {
        restart(false, 0);
    }

    public void restart(boolean flipped, String newFen) {
        if (!thinking) {
            this.flipped = flipped;
            currentFen = newFen;
            mHistoryList.clear();
            startPlay();
        }
    }

    public void restart(boolean flipped, int handicap) {
        if (!thinking) {
            this.flipped = flipped;
            int index = (handicap >= Position.STARTUP_FEN.length || handicap < 0) ? 0 : handicap;
            currentFen = Position.STARTUP_FEN[index];
            mHistoryList.clear();
            startPlay();
        }
    }

    public void retract() {
        if (!thinking) {
            String fen = popHistory();
            if (fen != null) {
                currentFen = fen;
                startPlay();
            }
        }
    }

    private void startPlay() {
        pos.fromFen(currentFen);
        sqSelected = mvLast = 0;
        resetTimer();
        startTimer();
        if (flipped && pos.sdPlayer == 0) {
            thinking();
        } else {
            mGameView.postRepaint();
        }
    }

    /**
     * Do not call this function in main thread
     * it will block the process util UI updated
     */
    private void blockRepaint() {
        mDrawBoardFinish = false;
        mGameView.postRepaint();
        while (!mDrawBoardFinish) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }

    public void clickSquare(int sq_) {
        if (thinking) {
            return;
        }
        int sq = (flipped ? Position.SQUARE_FLIP(sq_) : sq_);
        int pc = pos.squares[sq];
        if ((pc & Position.SIDE_TAG(pos.sdPlayer)) != 0) {
            if (sqSelected > 0) {
                drawSquare(sqSelected);
            }
            if (mvLast > 0) {
                drawMove(mvLast);
                mvLast = 0;
            }
            sqSelected = sq;
            drawSquare(sq);
            playSound(RESP_CLICK);
            mGameView.postRepaint();
        } else if (sqSelected > 0) {
            int mv = Position.MOVE(sqSelected, sq);
            if (!pos.legalMove(mv)) {
                return;
            }
            if (!pos.makeMove(mv)) {
                playSound(RESP_ILLEGAL);
                return;
            }
            int response = pos.inCheck() ? RESP_CHECK :
                    pos.captured() ? RESP_CAPTURE : RESP_MOVE;
            if (pos.captured()) {
                pos.setIrrev();
            }
            mvLast = mv;
            sqSelected = 0;
            drawMove(mv);
            playSound(response);
            
            // 切换玩家计时器
            switchPlayerTimer();
            
            if (!getResult()) {
                thinking();
            } else {
                mGameView.postRepaint();
            }
        }
    }

    private void drawSquare(int sq_) {
        int sq = (flipped ? Position.SQUARE_FLIP(sq_) : sq_);
        int x = Position.FILE_X(sq) - Position.FILE_LEFT;
        int y = Position.RANK_Y(sq) - Position.RANK_TOP;
        //canvas.postRepaint(x, y, SQUARE_SIZE, SQUARE_SIZE);
    }

    private void drawMove(int mv) {
        //drawSquare(Position.SRC(mv));
        //drawSquare(Position.DST(mv));
    }

    private void playSound(int response) {
        if (mGameCallback != null) {
            mGameCallback.postPlaySound(response);
        }
    }

    private void resetTimer() {
        stopTimer();
        redTimeLeft = gameTime * 1000;
        blackTimeLeft = gameTime * 1000;
        isRedTurn = pos.sdPlayer == Position.RED;
        currentPlayerTimeLeft = isRedTurn ? redTimeLeft : blackTimeLeft;
    }

    private void startTimer() {
        timer = new Timer();
        timerTask = new TimerTask() {
            @Override
            public void run() {
                if (thinking) return;
                
                currentPlayerTimeLeft -= 1000;
                
                // 更新显示
                updateTimerDisplay();
                
                // 检查时间是否用完
                if (currentPlayerTimeLeft <= 0) {
                    // 时间用完，判定当前玩家输棋
                    stopTimer();
                    
                    // 判定胜负
                    if (isRedTurn) {
                        // 红方时间用完，黑方胜
                        playSound(RESP_LOSS);
                        showMessage(R.string.play_too_long_as_lose);
                    } else {
                        // 黑方时间用完，红方胜
                        playSound(RESP_WIN);
                        showMessage(R.string.pc_play_too_long_as_lose);
                    }
                }
            }
        };
        timer.schedule(timerTask, 1000, 1000);
    }

    private void stopTimer() {
        if (timer != null) {
            timer.cancel();
            timer = null;
        }
        if (timerTask != null) {
            timerTask.cancel();
            timerTask = null;
        }
    }

    private void updateTimerDisplay() {
        if (mGameCallback != null) {
            mGameCallback.postUpdateTimer(redTimeLeft, blackTimeLeft);
        }
    }

    private void switchPlayerTimer() {
        // 保存当前玩家剩余时间
        if (isRedTurn) {
            redTimeLeft = currentPlayerTimeLeft;
        } else {
            blackTimeLeft = currentPlayerTimeLeft;
        }
        // 切换玩家
        isRedTurn = !isRedTurn;
        // 设置新玩家的剩余时间
        currentPlayerTimeLeft = isRedTurn ? redTimeLeft : blackTimeLeft;
        // 如果是步时制，重置当前步的时间
        if (moveTime > 0) {
            currentPlayerTimeLeft = moveTime * 1000;
        }
    }

    private void showMessage(String message) {
        if (mGameCallback != null) {
            mGameCallback.postShowMessage(message);
        }
    }

    private void showMessage(int stringResId) {
        if (mGameCallback != null) {
            mGameCallback.postShowMessage(stringResId);
        }
    }

    @Override
    public void run() {
        thinking = true;
        mGameCallback.postStartThink();
        int mv = mvLast;
        search.prepareSearch();
        blockRepaint();
        mvLast = search.searchMain(100 << level);
        pos.makeMove(mvLast);
        drawMove(mv);
        drawMove(mvLast);
        int response = pos.inCheck() ? RESP_CHECK2 :
                pos.captured() ? RESP_CAPTURE2 : RESP_MOVE2;
        if (pos.captured()) {
            pos.setIrrev();
        }
        
        // AI走棋完成，切换玩家计时器
        switchPlayerTimer();
        
        getResult(response);
        thinking = false;
        mGameView.postRepaint();
        mGameCallback.postEndThink();
    }

    private void thinking() {
        mExecutor.submit(this);
    }

    private boolean getResult() {
        return getResult(-1);
    }

    private boolean getResult(int response) {
        if (pos.isMate()) {
            playSound(response < 0 ? RESP_WIN : RESP_LOSS);
            showMessage(response < 0 ?
                    R.string.congratulations_you_win : R.string.you_lose_and_try_again);
            return true;
        }
        int vlRep = pos.repStatus(3);
        if (vlRep > 0) {
            vlRep = (response < 0 ? pos.repValue(vlRep) : -pos.repValue(vlRep));
            playSound(vlRep > Position.WIN_VALUE ? RESP_LOSS :
                    vlRep < -Position.WIN_VALUE ? RESP_WIN : RESP_DRAW);
            showMessage(vlRep > Position.WIN_VALUE ?
                    R.string.play_too_long_as_lose : vlRep < -Position.WIN_VALUE ?
                    R.string.pc_play_too_long_as_lose : R.string.standoff_as_draw);
            return true;
        }
        if (pos.moveNum > 100) {
            playSound(RESP_DRAW);
            showMessage(R.string.both_too_long_as_draw);
            return true;
        }
        if (response >= 0) {
            playSound(response);
            pushHistory(currentFen);
            currentFen = pos.toFen();
        }
        return false;
    }

    private void pushHistory(String fen) {
        if (mHistoryList.size() >= GameConfig.MAX_HISTORY_SIZE) {
            mHistoryList.poll();
        }
        mHistoryList.offer(fen);
    }

    private String popHistory() {
        if (mHistoryList.size() == 0) {
            showMessage(R.string.no_more_histories);
            playSound(RESP_ILLEGAL);
            return null;
        }
        playSound(RESP_MOVE2);
        return mHistoryList.pollLast();
    }
}
