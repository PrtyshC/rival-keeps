package com.rivalkeeps.client.tutorial;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComponent;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.client.ui.Ui;

/**
 * The see-through layer above the battle screen: it dims everything except a spotlight, draws the text box
 * with its Next and Back buttons, the small free-play tip, the always-visible Skip button, and the yes/no
 * card used for "skip?" and "you are ready". While a lesson is explained it owns every click and key, so
 * nothing reaches the game; while the learner is doing something it only owns its own box and buttons, so
 * clicks fall through to the game below. Swing thread only.
 */
final class TutorialOverlay extends JComponent {

    private static final long serialVersionUID = 1L;

    /** What the overlay is showing right now. */
    enum Mode { NONE, EXPLAIN, DO, FREE, MODAL }

    private static final int PAD = TutorialPainter.PAD;
    private static final int LINE = TutorialPainter.LINE;
    private static final int GAP = 12;
    private static final int MODAL_LOW_Y = 520;
    private static final Rectangle SKIP = new Rectangle(8, 86, 150, 30);
    private static final Rectangle TIP = new Rectangle(ClientMain.WIDTH / 2 - 330, 88, 660, 32);

    private final transient Runnable onNext;
    private final transient Runnable onBack;
    private final JButton next = Ui.button("Next", this::pressNext);
    private final JButton back = Ui.button("Back", this::pressBack);
    private final JButton skip = Ui.button("Skip tutorial", () -> { });
    private final JButton yes = Ui.button("", () -> { });
    private final JButton no = Ui.button("", () -> { });
    private final JButton mid = Ui.button("", () -> { });
    private transient Runnable onMid = () -> { };
    private boolean three;
    private transient Runnable onYes = () -> { };
    private transient Runnable onNo = () -> { };
    private Mode mode = Mode.NONE;
    private Mode before = Mode.NONE;
    private String stepLabel = "";
    private String text = "";
    private String modalText = "";
    private boolean canBack;
    private String hint = "";
    private String tip = "";
    private String modalTitle = "";
    private boolean modalLow;
    private transient List<Rectangle> spot = List.of();
    private final transient Rectangle box = new Rectangle();

    TutorialOverlay(Runnable onNext, Runnable onBack, Runnable onSkip) {
        this.onNext = onNext;
        this.onBack = onBack;
        setLayout(null);
        setOpaque(false);
        setFocusable(true);
        // Buttons never take focus, so the overlay keeps the keyboard while a lesson is explained.
        for (JButton b : List.of(next, back, skip, yes, no, mid)) {
            b.setFocusable(false);
            add(b);
        }
        skip.addActionListener(e -> onSkip.run());
        yes.addActionListener(e -> onYes.run());
        no.addActionListener(e -> onNo.run());
        mid.addActionListener(e -> onMid.run());
        skip.setBounds(SKIP);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (mode == Mode.EXPLAIN || mode == Mode.MODAL) {
                    onKey(e.getKeyCode());
                    e.consume();
                }
            }

            @Override
            public void keyTyped(KeyEvent e) {
                if (mode == Mode.EXPLAIN || mode == Mode.MODAL) {
                    e.consume();
                }
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (mode == Mode.EXPLAIN) {
                    pressNext();
                }
            }
        });
        refreshButtons();
    }

    Mode mode() {
        return mode;
    }

    /** The rectangle of the text box, for tests and for the placement check. */
    Rectangle box() {
        return new Rectangle(box);
    }

    /** A lesson to read: the game is paused, everything but the spotlight is dimmed. */
    void explain(String label, String body, List<Rectangle> lit, boolean canBack) {
        this.canBack = canBack;
        show(Mode.EXPLAIN, label, body, "", lit);
        requestFocusInWindow();
    }

    /** A lesson to do: the game runs, the spotlight pulses, clicks reach the game. */
    void action(String label, String body, List<Rectangle> lit) {
        show(Mode.DO, label, body, "", lit);
    }

    /** The spotlight moved (the learner opened another shop tab): light the new place and re-place the box. */
    void relight(List<Rectangle> lit) {
        if (!lit.equals(spot)) {
            spot = lit;
            place();
        }
    }

    /** Free play: no box, only the tip line when there is one. */
    void free() {
        show(Mode.FREE, "", "", "", List.of());
    }

    void hint(String line) {
        hint = line;
        if (mode == Mode.DO) {
            place();
        }
    }

    void tip(String line) {
        tip = line == null ? "" : line;
    }

    /** A yes/no card in the middle. The game below keeps running, as it does behind the Esc menu. */
    void ask(String title, String body, String yesLabel, Runnable yesAction, String noLabel, Runnable noAction) {
        ask(title, body, yesLabel, yesAction, noLabel, noAction, false);
    }

    /** low puts the card under the middle of the screen, so it does not cover the end card. */
    void ask(String title, String body, String yesLabel, Runnable yesAction, String noLabel, Runnable noAction,
            boolean low) {
        three = false;
        modalLow = low;
        if (mode != Mode.MODAL) {
            before = mode;
        }
        mode = Mode.MODAL;
        modalTitle = title;
        modalText = body;
        yes.setText(yesLabel);
        no.setText(noLabel);
        onYes = yesAction;
        onNo = noAction;
        place();
        requestFocusInWindow();
    }

    /** A card with three choices, low on the screen. The last one is what Esc picks. The card is wider to fit. */
    void askThree(String title, String body, String a, Runnable doA, String b, Runnable doB, String c,
            Runnable doC) {
        ask(title, body, a, doA, c, doC, true);
        three = true;
        mid.setText(b);
        onMid = doB;
        place();
    }

    /** Closes the yes/no card and goes back to what was showing. */
    void closeAsk() {
        if (mode == Mode.MODAL) {
            mode = before;
            place();
        }
    }

    private void show(Mode newMode, String label, String body, String note, List<Rectangle> lit) {
        mode = newMode;
        stepLabel = label;
        text = body;
        hint = note;
        spot = lit;
        place();
    }

    private void pressNext() {
        if (mode == Mode.EXPLAIN) {
            onNext.run();
        }
    }

    private void pressBack() {
        if (mode == Mode.EXPLAIN) {
            onBack.run();
        }
    }

    private void onKey(int code) {
        if (mode == Mode.MODAL) {
            if (code == KeyEvent.VK_ESCAPE) {
                onNo.run();
            }
        } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE || code == KeyEvent.VK_RIGHT) {
            pressNext();
        } else if ((code == KeyEvent.VK_LEFT || code == KeyEvent.VK_BACK_SPACE) && back.isVisible()) {
            pressBack();
        }
    }

    @Override
    public boolean contains(int x, int y) {
        return switch (mode) {
            case EXPLAIN, MODAL -> true;
            case DO -> box.contains(x, y) || SKIP.contains(x, y);
            case FREE -> SKIP.contains(x, y);
            case NONE -> false;
        };
    }

    // ---- layout ----

    /** Works out the text box: wide enough to read, tall enough for its lines, and clear of the spotlight. */
    private void place() {
        boolean modal = mode == Mode.MODAL;
        int width = modal ? (three ? 660 : 480) : mode == Mode.EXPLAIN ? 600 : 540;
        List<String> lines = TutorialPainter.wrap(getFontMetrics(TutorialPainter.BODY), body(), width - 2 * PAD);
        int height = PAD + (modal ? 34 : 24) + lines.size() * LINE + (hint.isEmpty() ? 0 : LINE + 4)
                + (mode == Mode.EXPLAIN || modal ? 54 : 0) + PAD - 6;
        int modalY = modalLow ? MODAL_LOW_Y : (ClientMain.HEIGHT - height) / 2;
        Rectangle at = modal ? new Rectangle((ClientMain.WIDTH - width) / 2, modalY, width, height)
                : TutorialPainter.clearSpot(spot, SKIP, width, height);
        box.setBounds(at);
        refreshButtons();
        repaint();
    }

    private String body() {
        return mode == Mode.MODAL ? modalText : text;
    }

    private List<String> lines() {
        return TutorialPainter.wrap(getFontMetrics(TutorialPainter.BODY), body(), box.width - 2 * PAD);
    }

    private void refreshButtons() {
        boolean explain = mode == Mode.EXPLAIN;
        boolean modal = mode == Mode.MODAL;
        next.setVisible(explain);
        back.setVisible(explain && canBack);
        yes.setVisible(modal);
        no.setVisible(modal);
        skip.setVisible(mode != Mode.NONE && !modal);
        int y = box.y + box.height - PAD - 36;
        next.setBounds(box.x + box.width - PAD - 110, y, 110, 40);
        back.setBounds(box.x + PAD, y, 110, 40);
        int w = three ? 190 : 200;
        yes.setBounds(box.x + PAD, y, w, 40);
        no.setBounds(box.x + box.width - PAD - w, y, w, 40);
        mid.setVisible(modal && three);
        mid.setBounds(box.x + (box.width - w) / 2, y, w, 40);
    }

    // ---- painting ----

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.quality(g);
        boolean lit = mode == Mode.EXPLAIN || mode == Mode.DO || (mode == Mode.MODAL && before != Mode.FREE);
        if (mode == Mode.EXPLAIN || mode == Mode.MODAL) {
            TutorialPainter.dim(g, mode == Mode.EXPLAIN ? spot : List.of());
        }
        if (lit) {
            TutorialPainter.outline(g, spot);
        }
        if (mode == Mode.EXPLAIN || mode == Mode.DO) {
            TutorialPainter.box(g, box, stepLabel, lines(), hint);
        } else if (mode == Mode.FREE && !tip.isEmpty()) {
            TutorialPainter.tip(g, TIP, tip);
        } else if (mode == Mode.MODAL) {
            TutorialPainter.modal(g, box, modalTitle, lines());
        }
        g.dispose();
    }
}
