package com.rivalkeeps.client.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TroopType;

/**
 * Turns what the server says into what the player sees and hears on the battlefield (spec Phase 12):
 * projectiles, explosions, dust, sparks, floating gold, lightning, tar, and screen shake. It has two
 * inputs. EVENT messages name things a snapshot cannot show (a shot, a drop of gold). Comparing each new
 * snapshot with the last one finds the rest: a troop that vanished has died, a lower castle HP is a hit.
 * Effects exist only on the client; the server never waits for them. EDT only.
 */
public final class BattleFx {

    private record Seen(double x, int hp, Side side, boolean building, boolean flying) {
    }

    private static final Color SPARK = new Color(0xFFE9A8);
    private static final Color COIN = new Color(0xFFD23F);
    private static final Color HEAL = new Color(0x7BE36A);
    private static final Color EMBER = new Color(0xFF8A2A);
    private static final Color TAR = new Color(38, 20, 52, 190);
    private static final long BOLT_MS = 260;
    private static final long ALARM_GAP_MS = 5000;
    private static final long HIT_SOUND_GAP_MS = 130;

    private final Camera camera;
    private final Particles particles = new Particles();
    private final Projectiles projectiles;
    private final Bursts bursts;
    private final FloatingText texts = new FloatingText();
    private final ScreenFx screen = new ScreenFx();
    private final Random random = new Random();
    private final Map<Side, Long> tarUntilMs = new EnumMap<>(Side.class);
    private Map<Long, Seen> before = new HashMap<>();
    private int castleA = -1;
    private int castleB = -1;
    private double boltX;
    private long boltStartMs = Long.MIN_VALUE / 2;
    private long lastAlarmMs = Long.MIN_VALUE / 2;
    private long lastUpdateMs;
    private long lastHitSoundMs;

    public BattleFx(Sprites sprites, Camera camera) {
        this.camera = camera;
        this.projectiles = new Projectiles(sprites);
        this.bursts = new Bursts(sprites);
    }

    public ScreenFx screen() {
        return screen;
    }

    public FloatingText texts() {
        return texts;
    }

    /** One EVENT message. f.get(0) is the event name; the rest are its fields (spec 7.5). */
    public void onEvent(List<String> f, Side mySide, long nowMs) {
        switch (f.get(0)) {
            case "SHOT" -> shot(Double.parseDouble(f.get(1)), Double.parseDouble(f.get(2)), f.get(3),
                    f.get(4).equals("1"), nowMs);
            case "EXPLODE" -> explode(camera.screenX(Double.parseDouble(f.get(1))), 1.3, 9, nowMs);
            case "SABOTAGE" -> explode(camera.screenX(Double.parseDouble(f.get(1))), 0.9, 4, nowMs);
            case "DROP" -> {
                double x = camera.screenX(Double.parseDouble(f.get(1)));
                texts.add("+" + f.get(2), x, ScreenLayout.LANE_Y - 40, Theme.GOLD, 18, nowMs);
                particles.burst(x, ScreenLayout.LANE_Y - 20, 8, COIN, 120, 0.7, 420);
                Sound.play("coin");
            }
            case "BONUS" -> bonus(f.get(1), f.get(2), mySide, nowMs);
            case "LIGHTNING" -> {
                boltX = camera.screenX(Double.parseDouble(f.get(1)));
                boltStartMs = nowMs;
                screen.flash(new Color(255, 255, 255, 110), 180, nowMs);
                particles.burst(boltX, ScreenLayout.LANE_Y - 10, 14, SPARK, 200, 0.5, 300);
                Sound.play("lightning");
            }
            case "POWER_USED" -> power(Side.valueOf(f.get(1)), PowerType.valueOf(f.get(2)), nowMs);
            default -> {
            }
        }
    }

    private void shot(double fromWorld, double toWorld, String shooter, boolean air, long nowMs) {
        Projectiles.Style style = Projectiles.Style.of(shooter);
        boolean fromTroop = shooter.equals(TroopType.ARCHER.name());
        double fromY = fromTroop ? ScreenLayout.LANE_Y - 22 : BuildingPainter.GROUND_Y - 84;
        double toY = air ? ScreenLayout.LANE_Y - 70 : ScreenLayout.LANE_Y - 12;
        projectiles.fire(style, camera.screenX(fromWorld), fromY, camera.screenX(toWorld), toY, nowMs);
        Sound.play(switch (style) {
            case BOLT, BIG_ARROW -> "shot_heavy";
            case FIRE, SLIME, STONE -> "shot_fire";
            default -> "shot_arrow";
        });
    }

    private void explode(double x, double scale, double shake, long nowMs) {
        bursts.explosion(x, ScreenLayout.LANE_Y - 30, scale, nowMs);
        particles.burst(x, ScreenLayout.LANE_Y - 30, 22, EMBER, 260, 0.8, 380);
        screen.shake(shake, nowMs);
        Sound.play(scale > 1 ? "explosion" : "sabotage");
    }

    /** A lucky roll from the minigame. Only the player who got it is told, so it shows over their castle. */
    private void bonus(String kind, String amount, Side mySide, long nowMs) {
        double x = BuildingPainter.castleCenterX(camera, mySide) + Arena.direction(mySide) * 70;
        String text = kind.equals("GOLD") ? "Bonus +" + amount : "Free Militia!";
        texts.add(text, x, ScreenLayout.LANE_Y - 110, Theme.GOLD, 20, nowMs);
        particles.burst(x, ScreenLayout.LANE_Y - 100, 14, COIN, 150, 0.8, 380);
        Sound.play(kind.equals("GOLD") ? "chest" : "recruit");
    }

    private void power(Side side, PowerType type, long nowMs) {
        double centre = camera.screenX(side == Side.A ? 250 : 750);
        String word = Catalog.CONFIG.powers().get(type).name().toUpperCase() + "!";
        // Each power has its own height, so two used together do not land on top of each other.
        texts.add(word, centre, ScreenLayout.BATTLE.y + 120 + type.ordinal() * 24, Theme.of(side), 28, nowMs);
        switch (type) {
            case RALLY -> {
                particles.burst(centre, ScreenLayout.LANE_Y, 30, COIN, 260, 0.9, -160);
                Sound.play("horn");
            }
            case VOLLEY -> {
                for (int i = 0; i < 16; i++) {
                    double x = camera.screenX((side == Side.A ? 30 : 530) + random.nextInt(440));
                    projectiles.fire(Projectiles.Style.RAIN, x - Arena.direction(side) * 110,
                            ScreenLayout.BATTLE.y + random.nextInt(50), x, ScreenLayout.LANE_Y, nowMs + i * 25L);
                }
                Sound.play("volley");
            }
            case REPAIR -> {
                before.values().stream().filter(seen -> seen.building() && seen.side() == side)
                        .forEach(seen -> particles.burst(camera.screenX(seen.x()), ScreenLayout.LANE_Y - 50, 12,
                                HEAL, 90, 0.9, -140));
                Sound.play("repair");
            }
            case TAR -> {
                tarUntilMs.put(side, nowMs + Catalog.CONFIG.powers().get(PowerType.TAR).durationMs());
                Sound.play("tar");
            }
            case STREAK_SHIELD -> Sound.play("shield");
            default -> {
            }
        }
    }

    /** Compares a new snapshot with the last one: deaths, hits, new buildings, and castle damage. */
    public void onSnapshot(Snapshot s, Side mySide, long nowMs) {
        Map<Long, Seen> now = new HashMap<>();
        for (EntityView e : s.entities()) {
            boolean building = e.kind() == EntityKind.BUILDING;
            boolean flying = !building
                    && Catalog.CONFIG.troops().get(TroopType.valueOf(e.type())).movement() == MovementType.AIR;
            now.put(e.id(), new Seen(e.x(), e.hp(), e.side(), building, flying));
            Seen old = before.get(e.id());
            double x = camera.screenX(e.x());
            if (old == null && building) {
                bursts.dust(x, BuildingPainter.GROUND_Y - 10, 1.6, nowMs);
                Sound.play("build");
            } else if (old != null && e.hp() < old.hp()) {
                double y = building ? BuildingPainter.GROUND_Y - 50 : TroopPainter.chestY(e.id(), flying);
                particles.burst(x, y, 3, SPARK, 110, 0.3, 300);
                if (nowMs - lastHitSoundMs > HIT_SOUND_GAP_MS) {
                    // A big fight lands dozens of hits a second. A few clangs carry it; all of them is noise.
                    lastHitSoundMs = nowMs;
                    Sound.play("hit_" + (1 + random.nextInt(3)));
                }
            }
        }
        before.forEach((id, old) -> {
            if (!now.containsKey(id)) {
                fell(old, id, nowMs);
            }
        });
        before = now;
        castleHit(Side.A, castleA, s.castleAHp(), mySide, nowMs);
        castleHit(Side.B, castleB, s.castleBHp(), mySide, nowMs);
        castleA = s.castleAHp();
        castleB = s.castleBHp();
        int mine = mySide == Side.A ? s.castleAHp() : s.castleBHp();
        int mineMax = mySide == Side.A ? s.castleAMax() : s.castleBMax();
        screen.danger(mine > 0 && mine < mineMax * 0.3);
    }

    private void fell(Seen old, long id, long nowMs) {
        double x = camera.screenX(old.x());
        if (old.building()) {
            bursts.explosion(x, BuildingPainter.GROUND_Y - 40, 1.2, nowMs);
            bursts.dust(x, BuildingPainter.GROUND_Y - 10, 2.0, nowMs);
            screen.shake(5, nowMs);
            Sound.play("explosion");
        } else {
            bursts.dust(x, TroopPainter.chestY(id, old.flying()) + 8, 1.0, nowMs);
            Sound.play("death");
        }
    }

    private void castleHit(Side side, int was, int is, Side mySide, long nowMs) {
        if (was < 0 || is >= was) {
            return;
        }
        double x = BuildingPainter.castleCenterX(camera, side);
        particles.burst(x, ScreenLayout.LANE_Y - 60, 6, SPARK, 160, 0.5, 400);
        screen.shake(Math.min(10, 2 + (was - is) / 40.0), nowMs);
        Sound.play("castle_hit");
        if (side == mySide) {
            screen.flash(new Color(255, 40, 40, 70), 260, nowMs);
            if (nowMs - lastAlarmMs > ALARM_GAP_MS) {
                lastAlarmMs = nowMs;
                texts.add("CASTLE UNDER ATTACK!", ScreenLayout.BATTLE.x + ScreenLayout.BATTLE.width / 2.0,
                        ScreenLayout.BATTLE.y + 110, Theme.DANGER, 26, nowMs);
                Sound.play("alarm");
            }
        }
    }

    /** Moves the particles and lands the shots. Call once per frame, before drawing. */
    public void update(long nowMs) {
        double seconds = lastUpdateMs == 0 ? 0 : Math.min(0.1, (nowMs - lastUpdateMs) / 1000.0);
        lastUpdateMs = nowMs;
        particles.update(seconds);
        for (Projectiles.Landed hit : projectiles.land(nowMs)) {
            if (hit.style() == Projectiles.Style.FIRE) {
                bursts.explosion(hit.x(), hit.y() - 10, 0.7, nowMs);
            } else {
                particles.burst(hit.x(), hit.y(), 2, SPARK, 70, 0.25, 200);
            }
        }
    }

    /** Things on the ground, drawn before the troops: tar on the road. */
    public void drawUnder(Graphics2D g, long nowMs) {
        tarUntilMs.forEach((side, until) -> {
            if (nowMs < until) {
                g.setColor(TAR);
                int left = (int) camera.screenX(side == Side.A ? 45 : 500);
                for (int i = 0; i < 12; i++) {
                    int wobble = (int) (4 * Math.sin(nowMs / 300.0 + i));
                    g.fillOval(left + i * 49, ScreenLayout.LANE_Y - 6 + (i % 3) * 8 + wobble, 70, 22);
                }
            }
        });
    }

    /** Things in the air, drawn after the troops. */
    public void drawOver(Graphics2D g, long nowMs) {
        bursts.draw(g, nowMs);
        projectiles.draw(g, nowMs);
        particles.draw(g);
        if (nowMs - boltStartMs < BOLT_MS) {
            drawBolt(g);
        }
        texts.draw(g, nowMs);
    }

    /** A jagged line from the top of the view to the struck troop, redrawn with new kinks each frame. */
    private void drawBolt(Graphics2D g) {
        int steps = 9;
        int top = ScreenLayout.BATTLE.y;
        int[] xs = new int[steps + 1];
        int[] ys = new int[steps + 1];
        for (int i = 0; i <= steps; i++) {
            xs[i] = (int) boltX + (i == steps ? 0 : random.nextInt(37) - 18);
            ys[i] = top + (ScreenLayout.LANE_Y - 14 - top) * i / steps;
        }
        g.setStroke(new BasicStroke(6f));
        g.setColor(new Color(120, 180, 255, 150));
        g.drawPolyline(xs, ys, steps + 1);
        g.setStroke(new BasicStroke(2.5f));
        g.setColor(Color.WHITE);
        g.drawPolyline(xs, ys, steps + 1);
        g.setStroke(new BasicStroke(1f));
    }
}
