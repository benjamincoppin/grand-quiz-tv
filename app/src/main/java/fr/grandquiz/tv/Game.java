package fr.grandquiz.tv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Logique de la partie (même règles que la version PC). Tout s'exécute sur un seul fil. */
public class Game {
    interface Sender { void send(Object client, String msg); }

    static final List<String> AVATARS = Arrays.asList("momie", "pinup", "catcheur", "savant", "vampire", "pirate", "astronaute", "robot", "sorciere", "viking", "clown", "chef", "cowboy", "alien", "rockeur", "mamie", "chevalier");
    static final String[] COLORS = {"#e8384f", "#2f7bff", "#ffb703", "#21b866", "#a855f7", "#ff7a3d", "#14b8c4", "#ec4899"};
    static final Map<String, String[]> ROUNDS = new LinkedHashMap<>();
    static {
        ROUNDS.put("classique", new String[]{"Manche classique", "m1"});
        ROUNDS.put("mise", new String[]{"La mise", "m2"});
        ROUNDS.put("voleur", new String[]{"L'entartage", "x1"});
        ROUNDS.put("elimination", new String[]{"Éliminatoire", "m6"});
        ROUNDS.put("finale", new String[]{"La grande finale", "x5"});
    }
    static final int STEAL = 200, F_BONUS = 200, F_GOOD = 80, F_BAD = 80, F_TIME = 10, F_SOLO = 15;
    static final List<String> ITEMS = Arrays.asList("bombe", "blop", "grignotteur", "foire");
    static final Random R = new Random();

    static class Player {
        String id, name, color, avatar; long joined; int score, fp, streak, best, correctCount, bet; boolean connected, eliminated, spectator; Object ws;
        double level; boolean out, usedItem, foire; int outOrder; List<String> items = new ArrayList<>();
    }
    static class Ans { int choice; long ms; Ans(int c, long m) { choice = c; ms = m; } }
    static class Res { boolean ok, answered; int choice, delta; Long ms; }

    final ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor();
    final Store store; final Sender sender; final String phoneUrl;
    final LinkedHashMap<String, Player> players = new LinkedHashMap<>();
    final List<Object> tvs = new ArrayList<>();

    // état
    String phase = "lobby"; List<String> setPacks = new ArrayList<>(); int perRound = 5;
    List<String> setRounds = new ArrayList<>(Arrays.asList("classique", "mise", "voleur", "elimination", "finale")); boolean themeChoice = true, bonusOn = false; String special = "";
    List<String> rounds = new ArrayList<>(); int ri = -1, qi = -1, seq = 0; List<JSONObject> pool = new ArrayList<>();
    JSONObject qsrc; List<String> qanswers; int qcorrect, qtime; long qtotal; LinkedHashMap<String, Ans> ans = new LinkedHashMap<>(); LinkedHashMap<String, String> steals = new LinkedHashMap<>();
    boolean hasQ = false, counting = false; long t0 = 0, tc = 0, deadline = 0; ScheduledFuture<?> timer, drainT;
    Map<String, List<String>> fx = new HashMap<>(); List<JSONObject> itemLog = new ArrayList<>(); int outCount = 0; List<String> podiumOrder = null; long lastDrain = 0;
    String theme, chooser; List<String> themeOptions; String eventLine; Map<String, Res> results; String fastest; int nRight;

    Game(Store s, Sender snd, String url) { store = s; sender = snd; phoneUrl = url; }
    void run(Runnable r) { ex.execute(() -> { try { r.run(); } catch (Exception e) { e.printStackTrace(); } }); }

    // ---------- outils ----------
    static <T> T pick(List<T> l) { return l.get(R.nextInt(l.size())); }
    static String pick(String... a) { return a[R.nextInt(a.length)]; }
    List<Player> active() { List<Player> l = new ArrayList<>(); for (Player p : players.values()) if (!p.spectator) l.add(p); return l; }
    List<Player> connected() { List<Player> l = new ArrayList<>(); for (Player p : active()) if (p.connected) l.add(p); return l; }
    String hostId() { Player h = null; for (Player p : connected()) if (h == null || p.joined < h.joined) h = p; return h == null ? null : h.id; }
    void clearTimer() { if (timer != null) timer.cancel(false); timer = null; }
    void after(long ms, Runnable fn) { clearTimer(); deadline = System.currentTimeMillis() + ms; timer = ex.schedule(() -> { try { fn.run(); } catch (Exception e) { e.printStackTrace(); } }, ms, TimeUnit.MILLISECONDS); }
    String roundType() { return rounds.get(ri); }
    int roundLen() { return roundType().equals("finale") ? 999 : perRound; }
    boolean isFinale() { return ri >= 0 && ri < rounds.size() && roundType().equals("finale"); }
    double drainRate() { return Math.min(60, 12 + 4 * Math.max(0, qi)); }
    List<Player> alive() { List<Player> l = new ArrayList<>(); for (Player p : active()) if (!p.out) l.add(p); return l; }

    // ---------- déroulement ----------
    void startGame() {
        List<JSONObject> all = new ArrayList<>(); java.util.Set<String> seen = new java.util.HashSet<>();
        JSONArray packs = store.packs;
        for (int i = 0; i < packs.length(); i++) {
            JSONObject p = packs.optJSONObject(i);
            // thème spécial : seules ses questions ; sinon les packs spéciaux sont exclus
            if (!special.isEmpty()) { if (!(p.optBoolean("special") && p.optString("id").equals(special))) continue; }
            else { if (p.optBoolean("special")) continue; if (!setPacks.isEmpty() && !setPacks.contains(p.optString("id"))) continue; }
            JSONArray qs = p.optJSONArray("questions");
            for (int k = 0; qs != null && k < qs.length(); k++) {
                JSONObject q = qs.optJSONObject(k); boolean ok = !q.optString("text").isEmpty();
                for (int a = 0; a < 4; a++) if (q.optJSONArray("answers").optString(a).isEmpty()) ok = false;
                // une même question présente dans plusieurs packs n'est posée qu'une fois
                String key = java.text.Normalizer.normalize(q.optString("text").toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", " ").trim();
                if (ok && seen.add(key)) all.add(q);
            }
        }
        if (all.isEmpty() || active().isEmpty()) return;
        Collections.shuffle(all); pool = all;
        rounds = new ArrayList<>(); for (String r : setRounds) if (ROUNDS.containsKey(r)) rounds.add(r);
        if (rounds.isEmpty()) rounds.add("classique");
        for (Player p : active()) { p.score = 0; p.fp = 0; p.streak = 0; p.best = 0; p.correctCount = 0; p.out = false; p.level = 0; p.items.clear(); }
        podiumOrder = null; outCount = 0;
        ri = -1; phase = "intro"; eventLine = "a9";
        after(Math.max(14000, 7500 + active().size() * 1300L), this::nextRound); sync();
    }
    void nextRound() {
        ri++; qi = -1;
        if (ri >= rounds.size() || pool.isEmpty()) { endGame(); return; }
        for (Player p : active()) { p.eliminated = false; p.fp = 0; p.items.clear(); }
        boolean fin = roundType().equals("finale");
        if (bonusOn && !fin && active().size() >= 2) for (Player p : active()) for (int k = 0; k < 3; k++) p.items.add(pick(ITEMS));
        if (fin) { outCount = 0; for (Player p : active()) { p.level = Math.max(0, p.score) + F_BONUS; p.out = false; p.outOrder = 0; } }
        phase = "round"; eventLine = ROUNDS.get(roundType())[1]; theme = null; themeOptions = null; chooser = null;
        after(10000, this::startTheme); sync();
    }
    List<String> themesAvailable() {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (JSONObject q : pool) { String t = q.optString("theme"); if (!t.isEmpty()) n.put(t, n.getOrDefault(t, 0) + 1); }
        List<String> l = new ArrayList<>(); for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() >= Math.min(2, roundLen())) l.add(e.getKey());
        return l;
    }
    void startTheme() {
        List<String> th = themesAvailable();
        if (!themeChoice || !special.isEmpty() || roundType().equals("finale") || th.size() < 2) { nextQuestion(); return; }
        List<Player> c = connected(); if (c.isEmpty()) { nextQuestion(); return; }
        int low = Integer.MAX_VALUE; for (Player p : c) low = Math.min(low, p.score);
        List<Player> cand = new ArrayList<>(); for (Player p : c) if (p.score == low) cand.add(p);
        chooser = pick(cand).id; Collections.shuffle(th); themeOptions = new ArrayList<>(th.subList(0, Math.min(3, th.size())));
        phase = "theme"; eventLine = null;
        after(15000, () -> chooseTheme(pick(themeOptions))); sync();
    }
    void chooseTheme(String t) {
        if (!phase.equals("theme") || themeOptions == null || !themeOptions.contains(t)) return;
        theme = t; phase = "themeChosen"; eventLine = "m8";
        after(5500, this::nextQuestion); sync();
    }
    JSONObject takeQuestion() {
        int idx = 0;
        if (theme != null) for (int i = 0; i < pool.size(); i++) if (pool.get(i).optString("theme").equals(theme)) { idx = i; break; }
        return pool.remove(idx);
    }
    void nextQuestion() {
        qi++;
        String t = roundType();
        int alive = 0; for (Player p : active()) if (!p.eliminated) alive++;
        if (t.equals("finale")) { int al = alive().size(); boolean solo = active().size() == 1; if (pool.isEmpty() || al == 0 || (!solo && al <= 1) || (solo && qi >= F_SOLO) || qi >= 60) { finaleEnd(); return; } }
        else if (qi >= roundLen() || pool.isEmpty() || (t.equals("elimination") && qi > 0 && alive <= 1 && active().size() > 1)) { roundEnd(); return; }
        qsrc = takeQuestion(); hasQ = true;
        qanswers = new ArrayList<>(); for (int i = 0; i < 4; i++) qanswers.add(qsrc.optJSONArray("answers").optString(i));
        qcorrect = qsrc.optInt("correct"); qtime = qsrc.optInt("time", 15); ans = new LinkedHashMap<>(); steals = new LinkedHashMap<>();
        for (Player p : active()) { p.bet = 0; p.usedItem = false; p.foire = false; }
        fx = new HashMap<>(); itemLog = new ArrayList<>();
        if (t.equals("mise")) {
            phase = "bet"; eventLine = "x8";
            for (Player p : active()) p.bet = betOptions(p).get(0);
            after(12000, this::readQuestion); sync();
        } else if (t.equals("finale")) finaleQuestion();
        else readQuestion();
    }
    List<Integer> betOptions(Player p) {
return Arrays.asList(100, 200, 300);
    }
    void readQuestion() {
        phase = "answer"; seq++; eventLine = null; counting = false; t0 = System.currentTimeMillis(); qtotal = 0;
        final int s = seq;
        after(25000, () -> { if (s == seq) startCountdown(); }); sync();
    }
    boolean canAnswer(Player p) { return p != null && !p.spectator && !(ri >= 0 && ri < rounds.size() && roundType().equals("elimination") && p.eliminated) && !(isFinale() && p.out); }
    boolean allAnswered() { for (Player p : active()) if (canAnswer(p) && !ans.containsKey(p.id) && p.connected) return false; return true; }
    void startCountdown() {
        if (!phase.equals("answer") || counting || isFinale()) return;
        counting = true; tc = System.currentTimeMillis(); qtotal = qtime * 1000L;
        if (allAnswered()) { after(800, this::reveal); sync(); return; }
        after(qtime * 1000L + 500, this::reveal); sync();
    }
    void onAnswer(Player p, int choice) {
        if (!phase.equals("answer") || !counting || !canAnswer(p) || ans.containsKey(p.id) || choice < 0 || choice > 3) return;
        ans.put(p.id, new Ans(choice, System.currentTimeMillis() - tc));
        if (isFinale()) { finaleAnswer(p, choice); return; }
        if (counting && allAnswered()) after(600, this::reveal);
        sync();
    }
    void reveal() {
        if (!phase.equals("answer")) return;
        String t = roundType(); long total = qtotal > 0 ? qtotal : qtime * 1000L;
        List<Player> elig = new ArrayList<>(); for (Player p : active()) if (canAnswer(p)) elig.add(p);
        List<Player> right = new ArrayList<>(); for (Player p : elig) { Ans a = ans.get(p.id); if (a != null && a.choice == qcorrect) right.add(p); }
        right.sort((a, b) -> Long.compare(ans.get(a.id).ms, ans.get(b.id).ms));
        results = new LinkedHashMap<>();
        for (Player p : elig) {
            Ans a = ans.get(p.id); boolean ok = a != null && a.choice == qcorrect; int d = 0;
            if (t.equals("classique")) d = ok ? 100 + (int) Math.round(400.0 * Math.max(0, total - a.ms) / total) : 0;
            if (t.equals("voleur")) d = ok ? 100 : 0;
            if (t.equals("mise")) d = ok ? p.bet : -p.bet;
            if (t.equals("elimination")) { d = ok ? 300 : 0; if (!ok) p.eliminated = true; }
            if (p.foire && d > 0) d *= 2;
            p.score += d; p.streak = ok ? p.streak + 1 : 0; p.best = Math.max(p.best, p.streak); if (ok) p.correctCount++;
            Res res = new Res(); res.ok = ok; res.answered = a != null; res.choice = a != null ? a.choice : -1; res.delta = d; res.ms = a != null ? a.ms : null;
            results.put(p.id, res);
        }
        nRight = right.size(); int nAns = ans.size();
        if (nAns == 0) eventLine = pick("f11", "f12", "f16", "f17");
        else if (nRight == 0) eventLine = pick("f13", "f14", "f15", "f18", "f1", "f2");
        else if (nRight == elig.size() && elig.size() > 1) eventLine = "b10";
        else if (nRight == 1 && elig.size() > 2) eventLine = "b11";
        else eventLine = pick("b1", "b2", "b3", "b4", "b5", "b6", "b7", "b8", "b9", "b12", "b13", "b14", "b15");
        fastest = right.isEmpty() ? null : right.get(0).id;
        phase = "reveal";
        if (t.equals("voleur") && nRight > 0 && active().size() > 1) after(4500, () -> { phase = "steal"; eventLine = "x2"; after(12000, this::endSteal); sync(); });
        else after(6000, this::nextQuestion);
        sync();
    }
    void onSteal(Player p, String victim) {
        Res r = results == null ? null : results.get(p.id);
        if (!phase.equals("steal") || r == null || !r.ok || !p.id.equals(fastest) || steals.containsKey(p.id) || p.id.equals(victim)) return;
        if (!victim.isEmpty() && !players.containsKey(victim)) return;
        steals.put(p.id, victim); endSteal();
    }
    void endSteal() {
        if (!phase.equals("steal")) return;
        Player th = fastest == null ? null : players.get(fastest);
        String v = th == null ? null : steals.get(th.id);
        if (v == null || v.isEmpty()) { if (th != null) steals.put(th.id, ""); }
        else {
            Player vp = players.get(v); Res r = results.get(th.id);
            if (vp != null && r != null) {
            int amt = Math.min(STEAL, Math.max(0, vp.score)); vp.score -= amt; th.score += amt; r.delta += amt;
            Res rv = results.get(vp.id); if (rv == null) { rv = new Res(); rv.choice = -1; results.put(vp.id, rv); } rv.delta -= amt;
            }
        }
        phase = "stolen"; eventLine = v == null || v.isEmpty() ? "x4" : pick("x3", "i8", "i7");
        after(5000, this::nextQuestion); sync();
    }
    void onItem(Player p, String item, String target) {
        if (!phase.equals("answer") || isFinale() || p.usedItem || !p.items.contains(item)) return;
        if (item.equals("foire")) { p.foire = true; target = p.id; }
        else { Player tp = players.get(target); if (tp == null || tp.id.equals(p.id) || tp.spectator || !canAnswer(tp) || ans.containsKey(tp.id)) return; fx.computeIfAbsent(tp.id, k -> new ArrayList<>()).add(item); }
        p.items.remove(item); p.usedItem = true;
        try { itemLog.add(new JSONObject().put("from", p.id).put("to", target).put("item", item).put("at", System.currentTimeMillis())); } catch (Exception ignored) { }
        sync();
    }
    void roundEnd() {
        if (roundType().equals("elimination")) { List<Player> alive = new ArrayList<>(); for (Player p : active()) if (!p.eliminated) alive.add(p); if (alive.size() == 1 && active().size() > 1) alive.get(0).score += 500; }
        phase = "scores"; hasQ = false;
        List<Player> s = active(); s.sort((a, b) -> b.score - a.score);
        eventLine = s.size() > 1 && s.get(0).score == s.get(1).score ? "s4" : pick("s1", "s2", "s5", "s8");
        after(12000, this::nextRound); sync();
    }
    void endGame() { clearTimer(); stopDrain(); phase = "podium"; hasQ = false; eventLine = "v1"; sync(); }

    // ---------- finale : l'échelle ----------
    void stopDrain() { if (drainT != null) drainT.cancel(false); drainT = null; }
    void finaleQuestion() {
        phase = "answer"; seq++; eventLine = qi == 0 ? null : (R.nextInt(5) == 0 ? "q1" : null); counting = false; t0 = System.currentTimeMillis(); qtime = F_TIME;
        final int s = seq; long show = Math.min(3500, 1200 + qsrc.optString("text").length() * 30L);
        after(show, () -> { if (s != seq) return; counting = true; tc = System.currentTimeMillis(); lastDrain = tc; qtotal = F_TIME * 1000L; after(F_TIME * 1000L, this::finaleReveal); sync(); });
        if (drainT == null) drainT = ex.scheduleAtFixedRate(() -> { try { drainTick(); } catch (Exception e) { e.printStackTrace(); } }, 250, 250, TimeUnit.MILLISECONDS);
        sync();
    }
    void knockOut(Player p) { if (p.out) return; p.level = 0; p.out = true; p.outOrder = ++outCount; }
    boolean finaleOver() { int al = alive().size(); return al == 0 || (active().size() > 1 && al <= 1); }
    void drainTick() {
        if (!isFinale() || !phase.equals("answer") || !counting) return;
        long now = System.currentTimeMillis(); double dt = (now - lastDrain) / 1000.0; lastDrain = now;
        boolean ko = false;
        for (Player p : alive()) if (!ans.containsKey(p.id)) { p.level -= drainRate() * dt; if (p.level <= 0) { knockOut(p); ko = true; } }
        if (ko) eventLine = pick("f6", "i6", "i4");
        if (finaleOver()) { finaleReveal(); return; }
        sync();
    }
    void finaleAnswer(Player p, int choice) {
        boolean ok = choice == qcorrect;
        p.level += ok ? F_GOOD : -F_BAD; if (ok) { p.correctCount++; p.streak++; p.best = Math.max(p.best, p.streak); } else p.streak = 0;
        if (p.level <= 0) knockOut(p);
        boolean all = true; for (Player x : alive()) if (!ans.containsKey(x.id) && x.connected) all = false;
        if (finaleOver() || all) after(300, this::finaleReveal);
        sync();
    }
    void finaleReveal() {
        if (!phase.equals("answer")) return;
        results = new LinkedHashMap<>(); nRight = 0;
        for (Player p : active()) { Ans a = ans.get(p.id); Res r = new Res(); r.answered = a != null; r.ok = a != null && a.choice == qcorrect; r.choice = a == null ? -1 : a.choice; r.delta = a == null ? 0 : (r.ok ? F_GOOD : -F_BAD); r.ms = a == null ? null : a.ms; results.put(p.id, r); if (r.ok) nRight++; }
        fastest = null; phase = "reveal"; eventLine = null;
        after(1800, this::nextQuestion); sync();
    }
    void finaleEnd() {
        stopDrain(); hasQ = false;
        List<Player> l = active();
        l.sort((a, b) -> a.out != b.out ? (a.out ? 1 : -1) : a.out ? b.outOrder - a.outOrder : Double.compare(b.level, a.level));
        podiumOrder = new ArrayList<>(); for (Player p : l) podiumOrder.add(p.id);
        if (ri + 1 >= rounds.size()) endGame(); else roundEnd();
    }
    void backToLobby() {
        clearTimer(); stopDrain(); podiumOrder = null; phase = "lobby"; ri = -1; qi = -1; hasQ = false; theme = null; themeOptions = null; chooser = null; eventLine = null; results = null; counting = false;
        for (Player p : active()) { p.score = 0; p.eliminated = false; p.out = false; p.items.clear(); }
        sync();
    }

    // ---------- synchronisation ----------
    JSONObject baseState() throws Exception {
        JSONObject s = new JSONObject();
        s.put("phase", phase); s.put("seq", seq); s.put("url", phoneUrl);
        String host = hostId(); s.put("host", host == null ? JSONObject.NULL : host);
        JSONArray pl = new JSONArray(); List<Player> act = active(); act.sort((a, b) -> Long.compare(a.joined, b.joined));
        for (Player p : act) {
            JSONObject o = new JSONObject();
            o.put("id", p.id); o.put("name", p.name); o.put("color", p.color); o.put("avatar", p.avatar); o.put("score", p.score); o.put("fp", p.fp); o.put("connected", p.connected);
            o.put("eliminated", p.eliminated); o.put("answered", hasQ && ans.containsKey(p.id)); o.put("bet", phase.equals("bet") ? JSONObject.NULL : (Object) p.bet);
            o.put("level", (int) Math.round(p.level)); o.put("out", p.out); o.put("nItems", p.items.size());
            o.put("streak", p.streak); o.put("best", p.best); o.put("correct", p.correctCount); pl.put(o);
        }
        s.put("players", pl);
        if (ri >= 0 && ri < rounds.size()) {
            JSONObject r = new JSONObject(); String t = roundType();
            r.put("type", t); r.put("name", ROUNDS.get(t)[0]); r.put("index", ri); r.put("count", rounds.size()); r.put("qi", qi); r.put("qn", roundLen()); r.put("rate", drainRate());
            if (t.equals("finale")) { int top = 0; for (Player p : active()) top = Math.max(top, Math.max(0, p.score) + F_BONUS); r.put("top", top); }
            s.put("round", r);
        } else s.put("round", JSONObject.NULL);
        long rem = timer != null && !timer.isDone() ? Math.max(0, deadline - System.currentTimeMillis() - (phase.equals("answer") && !isFinale() ? 500 : 0)) : 0;
        s.put("remaining", rem); s.put("counting", counting);
        if (eventLine != null) s.put("event", new JSONObject().put("line", eventLine)); else s.put("event", JSONObject.NULL);
        JSONObject st = new JSONObject(); st.put("packs", new JSONArray(setPacks)); st.put("perRound", perRound); st.put("rounds", new JSONArray(setRounds)); st.put("themeChoice", themeChoice); st.put("special", special); st.put("bonus", bonusOn);
        s.put("settings", st);
        s.put("theme", theme == null ? JSONObject.NULL : theme);
        s.put("themeOptions", phase.equals("theme") && themeOptions != null ? new JSONArray(themeOptions) : JSONObject.NULL);
        s.put("chooser", chooser == null ? JSONObject.NULL : chooser);
        JSONArray pk = new JSONArray();
        for (int i = 0; i < store.packs.length(); i++) { JSONObject p = store.packs.optJSONObject(i); pk.put(new JSONObject().put("id", p.optString("id")).put("name", p.optString("name")).put("n", p.optJSONArray("questions").length()).put("special", p.optBoolean("special"))); }
        s.put("packs", pk);
        if (hasQ && !phase.equals("bet")) {
            JSONObject q = new JSONObject();
            q.put("text", qsrc.optString("text")); q.put("answers", new JSONArray(qanswers)); q.put("time", qtime);
            for (String k : new String[]{"image", "audio", "tts", "theme"}) q.put(k, qsrc.optString(k)); q.put("difficulty", qsrc.optInt("difficulty", 1));
            if (phase.equals("reveal") || phase.equals("steal") || phase.equals("stolen")) {
                q.put("correct", qcorrect);
                JSONObject res = new JSONObject();
                for (Map.Entry<String, Res> e : results.entrySet()) { Res r = e.getValue(); res.put(e.getKey(), new JSONObject().put("ok", r.ok).put("answered", r.answered).put("choice", r.choice).put("delta", r.delta).put("ms", r.ms == null ? JSONObject.NULL : (Object) r.ms)); }
                s.put("results", new JSONObject().put("res", res).put("fastest", fastest == null ? JSONObject.NULL : fastest).put("nRight", nRight));
                JSONObject sl = new JSONObject(); for (Map.Entry<String, String> e : steals.entrySet()) sl.put(e.getKey(), e.getValue()); s.put("steals", sl);
            }
            s.put("q", q);
        }
        if (phase.equals("bet") && hasQ) s.put("betTheme", qsrc.optString("theme"));
        s.put("items", (phase.equals("answer") || phase.equals("reveal")) ? new JSONArray(itemLog) : new JSONArray());
        s.put("podiumOrder", podiumOrder == null ? JSONObject.NULL : new JSONArray(podiumOrder));
        return s;
    }
    void sync() {
        try {
            JSONObject base = baseState();
            String tvMsg = new JSONObject().put("t", "state").put("s", base).toString();
            for (Object ws : new ArrayList<>(tvs)) sender.send(ws, tvMsg);
            String host = hostId();
            for (Player p : players.values()) {
                if (p.ws == null || !p.connected) continue;
                JSONObject me = new JSONObject();
                me.put("id", p.id); me.put("isHost", p.id.equals(host)); me.put("canAnswer", !hasQ || canAnswer(p));
                Ans a = hasQ ? ans.get(p.id) : null; me.put("answer", a == null ? JSONObject.NULL : (Object) a.choice);
                me.put("bet", p.bet); me.put("betOptions", new JSONArray(betOptions(p)));
                String sv = steals.get(p.id); me.put("steal", sv == null ? JSONObject.NULL : sv);
                me.put("items", new JSONArray(p.items)); me.put("usedItem", p.usedItem); me.put("foire", p.foire);
                List<String> ef = fx.get(p.id); me.put("effects", new JSONArray(ef == null || !phase.equals("answer") ? new ArrayList<String>() : ef));
                sender.send(p.ws, new JSONObject().put("t", "state").put("s", base).put("me", me).toString());
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    // ---------- messages ----------
    final Map<Object, Player> byWs = new HashMap<>();
    void onClose(Object ws) {
        run(() -> {
            tvs.remove(ws);
            Player me = byWs.remove(ws);
            if (me != null && me.ws == ws) {
                me.connected = false;
                if (phase.equals("lobby")) ex.schedule(() -> run(() -> { if (!me.connected && phase.equals("lobby")) { players.remove(me.id); sync(); } }), 60, TimeUnit.SECONDS);
                sync();
            }
        });
    }
    void onMessage(Object ws, String raw) {
        run(() -> {
            JSONObject m; try { m = new JSONObject(raw); } catch (Exception e) { return; }
            String t = m.optString("t");
            if (t.equals("tv")) { if (!tvs.contains(ws)) tvs.add(ws); sync(); return; }
            if (t.equals("join")) {
                String name = m.optString("name", "").trim(); if (name.length() > 14) name = name.substring(0, 14); if (name.isEmpty()) name = "Joueur";
                Player me = players.get(m.optString("id", ""));
                if (me == null) {
                    me = new Player(); me.id = Store.uid(); me.joined = System.currentTimeMillis();
                    List<String> used = new ArrayList<>(); for (Player p : active()) used.add(p.color);
                    me.color = COLORS[R.nextInt(COLORS.length)]; for (String c : COLORS) if (!used.contains(c)) { me.color = c; break; }
                    if (players.size() >= 12) me.spectator = true;
                    players.put(me.id, me); eventLine = "a5";
                }
                me.name = name; String c = m.optString("color", ""); if (Arrays.asList(COLORS).contains(c)) me.color = c;
                String av = m.optString("avatar", ""); if (AVATARS.contains(av)) me.avatar = av;
                if (me.avatar == null) { List<String> usedA = new ArrayList<>(); for (Player p : active()) usedA.add(p.avatar); me.avatar = pick(AVATARS); for (String x : AVATARS) if (!usedA.contains(x)) { me.avatar = x; break; } }
                if (me.ws != null && me.ws != ws) byWs.remove(me.ws);
                me.ws = ws; me.connected = true; byWs.put(ws, me);
                try { sender.send(ws, new JSONObject().put("t", "joined").put("id", me.id).put("colors", new JSONArray(Arrays.asList(COLORS))).toString()); } catch (Exception ignored) { }
                sync(); return;
            }
            if (tvs.contains(ws)) {
                if (t.equals("readDone") && m.optInt("seq") == seq) startCountdown();
                if (t.equals("start") && phase.equals("lobby")) startGame();
                return;
            }
            Player me = byWs.get(ws); if (me == null) return;
            switch (t) {
                case "answer": onAnswer(me, m.optInt("choice", -1)); break;
                case "bet": if (phase.equals("bet") && betOptions(me).contains(m.optInt("value"))) { me.bet = m.optInt("value"); sync(); } break;
                case "steal": onSteal(me, m.optString("victim")); break;
                case "item": onItem(me, m.optString("item"), m.optString("target")); break;
                case "theme": if (phase.equals("theme") && me.id.equals(chooser)) chooseTheme(m.optString("theme")); break;
                case "color": { String c = m.optString("color"); if (Arrays.asList(COLORS).contains(c)) { me.color = c; sync(); } break; }
                case "avatar": { String a = m.optString("avatar"); if (AVATARS.contains(a)) { me.avatar = a; sync(); } break; }
                case "leave": players.remove(me.id); byWs.remove(ws); sync(); return;
            }
            if (me.id.equals(hostId())) {
                if (t.equals("settings") && phase.equals("lobby")) {
                    JSONObject s = m.optJSONObject("settings"); if (s == null) s = new JSONObject();
                    setPacks = new ArrayList<>(); JSONArray pk = s.optJSONArray("packs");
                    for (int i = 0; pk != null && i < pk.length(); i++) setPacks.add(pk.optString(i));
                    perRound = Math.min(15, Math.max(2, s.optInt("perRound", 5)));
                    setRounds = new ArrayList<>(); JSONArray rd = s.optJSONArray("rounds");
                    for (int i = 0; rd != null && i < rd.length(); i++) if (ROUNDS.containsKey(rd.optString(i))) setRounds.add(rd.optString(i));
                    themeChoice = s.optBoolean("themeChoice", true); bonusOn = s.optBoolean("bonus", false);
                    special = ""; String sp = s.optString("special", "");
                    for (int i = 0; i < store.packs.length(); i++) { JSONObject p = store.packs.optJSONObject(i); if (p.optBoolean("special") && p.optString("id").equals(sp)) special = sp; }
                    sync();
                }
                if (t.equals("start") && phase.equals("lobby")) startGame();
                if (t.equals("skip")) {
                    if (phase.equals("answer") && !counting && !isFinale()) startCountdown();
                    else if (timer != null) {
                        Runnable fn = null;
                        switch (phase) {
                            case "intro": case "scores": fn = this::nextRound; break;
                            case "round": fn = this::startTheme; break;
                            case "theme": fn = () -> chooseTheme(pick(themeOptions)); break;
                            case "themeChosen": case "reveal": case "stolen": fn = this::nextQuestion; break;
                            case "bet": fn = this::readQuestion; break;
                            case "answer": fn = isFinale() ? this::finaleReveal : this::reveal; break;
                            case "steal": fn = this::endSteal; break;
                        }
                        if (fn != null) { clearTimer(); fn.run(); }
                    }
                }
                if (t.equals("lobby")) backToLobby();
                if (t.equals("kick")) { players.remove(m.optString("id")); sync(); }
            }
        });
    }
}
