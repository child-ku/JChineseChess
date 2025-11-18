package com.hzy.chinese.jchess.game;


import com.hzy.chinese.jchess.R;
import com.hzy.chinese.jchess.xqwlight.Position;
import com.hzy.chinese.jchess.xqwlight.Search;

import java.util.ArrayDeque;
import java.util.Deque;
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
    private int gameMode = GameConfig.GAME_MODE_STANDARD;
    // Jieqi mode: 0 = covered, 1 = revealed
    private boolean[][] jieqiRevealed = new boolean[9][10];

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
                    if (gameMode == GameConfig.GAME_MODE_JIEQI) {
                        // In Jieqi mode, draw covered piece if not revealed
                        if (isJieqiPieceCovered(xx, yy)) {
                            // Draw covered piece (using a special image)
                            // Note: We need to add a covered piece image to resources
                            mGameView.drawPiece(15, xx, yy); // Assuming index 15 is covered piece
                        } else {
                            mGameView.drawPiece(pc, xx, yy);
                        }
                    } else {
                        mGameView.drawPiece(pc, xx, yy);
                    }
                }
                if (sq == sqSelected || sq == Position.SRC(mvLast) ||
                        sq == Position.DST(mvLast)) {
                    mGameView.drawSelected(xx, yy);
                }
            }
        }
        mDrawBoardFinish = true;
    }
    
    private boolean isJieqiPieceCovered(int xx, int yy) {
        if (xx < 0 || xx >= 9 || yy < 0 || yy >= 10) {
            return false;
        }
        return !jieqiRevealed[xx][yy];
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

    public void setGameMode(int mode) {
        this.gameMode = mode;
    }
    
    public int getGameMode() {
        return gameMode;
    }
    
    public void restart(boolean flipped, int handicap) {
        if (!thinking) {
            this.flipped = flipped;
            int index = (handicap >= Position.STARTUP_FEN.length || handicap < 0) ? 0 : handicap;
            currentFen = Position.STARTUP_FEN[index];
            mHistoryList.clear();
            // Initialize jieqi mode
            if (gameMode == GameConfig.GAME_MODE_JIEQI) {
                initJieqiMode();
            }
            startPlay();
        }
    }
    
    private void initJieqiMode() {
        // Initialize all pieces as covered in jieqi mode
        for (int i = 0; i < 9; i++) {
            for (int j = 0; j < 10; j++) {
                jieqiRevealed[i][j] = false;
            }
        }
        
        // In jieqi mode, we need to randomize the pieces except kings
        // Create a list of all pieces except kings
        java.util.List<Integer> pieces = new java.util.ArrayList<>();
        
        // Red pieces (except king)
        pieces.add(Position.PIECE_ADVISOR + 1); // Red Advisor
        pieces.add(Position.PIECE_ADVISOR + 1); // Red Advisor
        pieces.add(Position.PIECE_BISHOP + 1);   // Red Bishop
        pieces.add(Position.PIECE_BISHOP + 1);   // Red Bishop
        pieces.add(Position.PIECE_KNIGHT + 1);   // Red Knight
        pieces.add(Position.PIECE_KNIGHT + 1);   // Red Knight
        pieces.add(Position.PIECE_ROOK + 1);     // Red Rook
        pieces.add(Position.PIECE_ROOK + 1);     // Red Rook
        pieces.add(Position.PIECE_CANNON + 1);   // Red Cannon
        pieces.add(Position.PIECE_CANNON + 1);   // Red Cannon
        pieces.add(Position.PIECE_PAWN + 1);     // Red Pawn
        pieces.add(Position.PIECE_PAWN + 1);     // Red Pawn
        pieces.add(Position.PIECE_PAWN + 1);     // Red Pawn
        pieces.add(Position.PIECE_PAWN + 1);     // Red Pawn
        pieces.add(Position.PIECE_PAWN + 1);     // Red Pawn
        
        // Black pieces (except king)
        pieces.add(Position.PIECE_ADVISOR + 8); // Black Advisor
        pieces.add(Position.PIECE_ADVISOR + 8); // Black Advisor
        pieces.add(Position.PIECE_BISHOP + 8);   // Black Bishop
        pieces.add(Position.PIECE_BISHOP + 8);   // Black Bishop
        pieces.add(Position.PIECE_KNIGHT + 8);   // Black Knight
        pieces.add(Position.PIECE_KNIGHT + 8);   // Black Knight
        pieces.add(Position.PIECE_ROOK + 8);     // Black Rook
        pieces.add(Position.PIECE_ROOK + 8);     // Black Rook
        pieces.add(Position.PIECE_CANNON + 8);   // Black Cannon
        pieces.add(Position.PIECE_CANNON + 8);   // Black Cannon
        pieces.add(Position.PIECE_PAWN + 8);     // Black Pawn
        pieces.add(Position.PIECE_PAWN + 8);     // Black Pawn
        pieces.add(Position.PIECE_PAWN + 8);     // Black Pawn
        pieces.add(Position.PIECE_PAWN + 8);     // Black Pawn
        pieces.add(Position.PIECE_PAWN + 8);     // Black Pawn
        
        // Shuffle the pieces
        java.util.Collections.shuffle(pieces);
        
        // Place the randomized pieces on the board, preserving king positions
        int pieceIndex = 0;
        for (int x = Position.FILE_LEFT; x <= Position.FILE_RIGHT; x++) {
            for (int y = Position.RANK_TOP; y <= Position.RANK_BOTTOM; y++) {
                int sq = Position.COORD_XY(x, y);
                int currentPiece = pos.squares[sq];
                
                // If it's not a king, replace with a random piece
                if ((currentPiece & 7) != Position.PIECE_KING) {
                    pos.squares[sq] = pieces.get(pieceIndex++);
                }
            }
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
            // Check if this is a Jieqi mode piece that needs to be revealed
            if (gameMode == GameConfig.GAME_MODE_JIEQI) {
                int xx = Position.FILE_X(sq) - Position.FILE_LEFT;
                int yy = Position.RANK_Y(sq) - Position.RANK_TOP;
                
                if (!jieqiRevealed[xx][yy]) {
                    // Reveal the piece
                    jieqiRevealed[xx][yy] = true;
                    playSound(RESP_CLICK);
                    mGameView.postRepaint();
                    return;
                }
            }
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
                playSound(RESP_ILLEGAL);
                // Shake the selected piece to indicate illegal move
                int selectedX = Position.FILE_X(sqSelected) - Position.FILE_LEFT;
                int selectedY = Position.RANK_Y(sqSelected) - Position.RANK_TOP;
                mGameView.shakePiece(selectedX, selectedY);
                return;
            }
            if (!pos.makeMove(mv)) {
                playSound(RESP_ILLEGAL);
                // Shake the selected piece to indicate illegal move
                int selectedX = Position.FILE_X(sqSelected) - Position.FILE_LEFT;
                int selectedY = Position.RANK_Y(sqSelected) - Position.RANK_TOP;
                mGameView.shakePiece(selectedX, selectedY);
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
