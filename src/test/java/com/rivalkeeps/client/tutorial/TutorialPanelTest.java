package com.rivalkeeps.client.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** The tutorial screen end to end: Skip and Surrender, pausing under the question, and the end cards. */
class TutorialPanelTest {

    private final TutorialTestSupport player = new TutorialTestSupport();
    private final List<Boolean> finished = new ArrayList<>();
    private final java.util.concurrent.atomic.AtomicBoolean freeStarted = new java.util.concurrent.atomic.AtomicBoolean();
    private final AtomicInteger advanced = new AtomicInteger();

    private static <T> T edt(Callable<T> job) throws Exception {
        Object[] box = new Object[2];
        SwingUtilities.invokeAndWait(() -> {
            try {
                box[0] = job.call();
            } catch (Exception e) {
                box[1] = e;
            }
        });
        if (box[1] != null) {
            throw (Exception) box[1];
        }
        @SuppressWarnings("unchecked")
        T result = (T) box[0];
        return result;
    }

    private TutorialPanel open(TutorialMode mode) throws Exception {
        return edt(() -> {
            TutorialPanel p = new TutorialPanel(TutorialTestSupport.quickConfig(), mode, finished::add,
                    advanced::incrementAndGet);
            p.setSize(1280, 720);
            p.doLayout();
            p.tap(m -> {
                player.onMessage(p.session(), m);
                if (m.type() == MessageType.MATCH_START && m.fields().get(0).equals("2")) {
                    freeStarted.set(true);
                }
            });
            p.start();
            return p;
        });
    }

    private void playUntil(TutorialPanel p, java.util.function.Predicate<TutorialSession> goal) throws Exception {
        TutorialTestSupport.await("the goal", () -> {
            try {
                return edt(() -> {
                    if (goal.test(p.session())) {
                        return true;
                    }
                    if (p.session().script().current().kind() == TutorialStep.Kind.EXPLAIN) {
                        p.next();
                    } else {
                        player.act(p.session());
                    }
                    return false;
                });
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static JButton button(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JButton b && text.equals(b.getText()) && b.isVisible()) {
                return b;
            }
            if (c instanceof Container inner) {
                JButton found = button(inner, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Clicks where a real mouse would land, because doClick() skips the overlay's hit test. */
    private static void mouseSkip(TutorialPanel p) throws Exception {
        edt(() -> {
            Component hit = SwingUtilities.getDeepestComponentAt(p, 80, 100);
            assertTrue(hit instanceof JButton b && b.getText().equals("Skip tutorial"), "the mouse hits " + hit);
            ((JButton) hit).doClick();
            assertEquals(TutorialOverlay.Mode.MODAL, p.overlay().mode());
            return null;
        });
    }

    @Test
    void theMouseReachesSkipInEveryKindOfStepAndSkippingLeaves() throws Exception {
        for (String stop : List.of("welcome", "type", "free")) {
            finished.clear();
            TutorialPanel p = open(TutorialMode.BASIC);
            try {
                playUntil(p, s -> s.script().current().id().equals(stop)
                        && (stop.equals("welcome") || s.snapshot() != null));
                mouseSkip(p);
                edt(() -> {
                    Component under = SwingUtilities.getDeepestComponentAt(p, 80, 100);
                    assertTrue(!(under instanceof JButton), "no second Skip under the card");
                    button(p, "Keep learning").doClick();
                    return null;
                });
                mouseSkip(p);
                edt(() -> {
                    button(p, "Skip tutorial").doClick();
                    return null;
                });
                assertEquals(List.of(false), finished, "left for the lobby from " + stop);
            } finally {
                edt(() -> {
                    p.stop();
                    return null;
                });
            }
        }
    }

    @Test
    void surrenderInALessonAsksTheSkipQuestionAndTheGameWaitsInADoStep() throws Exception {
        TutorialPanel p = open(TutorialMode.BASIC);
        try {
            playUntil(p, s -> s.script().current().id().equals("type") && s.snapshot() != null);
            Thread.sleep(300);
            p.session().link().send(Message.of(MessageType.SURRENDER));
            TutorialTestSupport.await("the card", () -> {
                try {
                    return edt(() -> p.overlay().mode() == TutorialOverlay.Mode.MODAL);
                } catch (Exception e) {
                    return false;
                }
            });
            assertTrue(finished.isEmpty(), "nothing ended yet");
            Thread.sleep(400);
            long tick = edt(() -> p.session().snapshot().tick());
            Thread.sleep(600);
            assertEquals(tick, edt(() -> p.session().snapshot().tick()), "the match is paused under the question");
            edt(() -> {
                button(p, "Keep learning").doClick();
                return null;
            });
            TutorialTestSupport.await("ticks again", () -> {
                try {
                    return edt(() -> p.session().snapshot().tick() > tick + 3);
                } catch (Exception e) {
                    return false;
                }
            });
        } finally {
            edt(() -> {
                p.stop();
                return null;
            });
        }
    }

    @Test
    void aLostFreePlayMatchOffersTryAgainAndPlaysANewMatch() throws Exception {
        TutorialPanel p = open(TutorialMode.BASIC);
        try {
            playUntil(p, s -> s.script().isFreePlay() && s.game().aiActive());
            p.session().link().send(Message.of(MessageType.SURRENDER));
            // Surrender is refused during the countdown, so keep asking until the real match takes it.
            TutorialTestSupport.await("the real match", () -> freeStarted.get());
            TutorialTestSupport.await("the surrender", () -> {
                p.session().link().send(Message.of(MessageType.SURRENDER));
                try {
                    Thread.sleep(300);
                    return edt(() -> p.session().hasEnded());
                } catch (Exception e) {
                    return false;
                }
            });
            TutorialTestSupport.await("the end card", () -> {
                try {
                    return edt(() -> button(p, "Try again") != null);
                } catch (Exception e) {
                    return false;
                }
            });
            assertNotNull(edt(() -> button(p, "Back to lobby")));
            assertEquals(null, edt(() -> button(p, "Play vs AI (Easy)")));
            edt(() -> {
                button(p, "Try again").doClick();
                return null;
            });
            TutorialTestSupport.await("a fresh match", () -> {
                try {
                    return edt(() -> !p.session().hasEnded() && !p.session().game().isOver()
                            && p.session().snapshot() != null && p.session().snapshot().elapsedMs() < 2000);
                } catch (Exception e) {
                    return false;
                }
            });
            assertTrue(finished.isEmpty());
        } finally {
            edt(() -> {
                p.stop();
                return null;
            });
        }
    }
}
