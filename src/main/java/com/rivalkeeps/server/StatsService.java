package com.rivalkeeps.server;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.db.StatsDao;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Answers GET_LEADERBOARD and GET_STATS (spec Phase 9). Both are reads, so they run on the read pool from
 * the asking client's reader thread and never wait behind the writer or touch a match.
 */
final class StatsService {

    private static final Logger LOG = Logger.getLogger(StatsService.class.getName());

    private final Storage storage;

    StatsService(Storage storage) {
        this.storage = storage;
    }

    /** LEADERBOARD: "rank,name,rating,wins,losses" items separated by ";". */
    void leaderboard(Session to) {
        try {
            List<StatsDao.Rank> ranks = storage.read(c -> new StatsDao(c).leaderboard());
            StringBuilder list = new StringBuilder();
            for (StatsDao.Rank r : ranks) {
                list.append(list.isEmpty() ? "" : ";").append(r.rank()).append(',').append(r.name()).append(',')
                        .append(r.rating()).append(',').append(r.wins()).append(',').append(r.losses());
            }
            to.send(Message.of(MessageType.LEADERBOARD, list.toString()));
        } catch (SQLException e) {
            fail(to, e);
        }
    }

    /**
     * STATS: name, rating, wins, losses, best streak, favorite troop, average match ms, and the asker's
     * head-to-head wins and losses against that player (both 0 when asking about yourself).
     */
    void stats(Session to, String name) {
        try {
            Optional<StatsDao.PlayerStats> found = storage.read(c -> new StatsDao(c).stats(name));
            if (found.isEmpty()) {
                to.send(Message.of(MessageType.ERROR, "NO_SUCH_USER", "there is no player called " + name));
                return;
            }
            StatsDao.PlayerStats s = found.get();
            StatsDao.HeadToHead h2h = s.userId() == to.userId() ? new StatsDao.HeadToHead(0, 0)
                    : storage.read(c -> new StatsDao(c).headToHead(to.userId(), s.userId()));
            to.send(Message.of(MessageType.STATS, s.name(), Integer.toString(s.rating()),
                    Integer.toString(s.wins()), Integer.toString(s.losses()), Integer.toString(s.bestStreak()),
                    s.favoriteTroop(), Long.toString(s.avgMatchMs()), Integer.toString(h2h.wins()),
                    Integer.toString(h2h.losses())));
        } catch (SQLException e) {
            fail(to, e);
        }
    }

    private static void fail(Session to, SQLException e) {
        LOG.log(Level.SEVERE, "stats read failed for " + to.name(), e);
        to.send(Message.of(MessageType.ERROR, "SERVER_ERROR", "the server could not read the stats"));
    }
}
