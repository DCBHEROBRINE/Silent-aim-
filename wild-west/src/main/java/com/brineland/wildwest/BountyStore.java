package com.brineland.wildwest;

import java.sql.*;
import java.util.*;

/** Durable transaction journal. Vault transfers cannot be atomic with this database. */
final class BountyStore implements AutoCloseable {
    private final Connection db;
    record Claim(String id,String target,String killer,long cents) {}
    BountyStore(String url) throws SQLException {
        db=DriverManager.getConnection(url);
        try(Statement s=db.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL"); s.execute("PRAGMA synchronous=FULL");
            s.execute("CREATE TABLE IF NOT EXISTS entries (id TEXT PRIMARY KEY, sponsor TEXT NOT NULL, target TEXT NOT NULL, cents INTEGER NOT NULL CHECK(cents > 0), status TEXT NOT NULL, claim_id TEXT, created INTEGER NOT NULL)");
            s.execute("CREATE TABLE IF NOT EXISTS claims (id TEXT PRIMARY KEY, target TEXT NOT NULL, killer TEXT NOT NULL, cents INTEGER NOT NULL, status TEXT NOT NULL, created INTEGER NOT NULL)");
        }
    }
    boolean pending() throws SQLException {return count("SELECT (SELECT COUNT(*) FROM entries WHERE status='PENDING')+(SELECT COUNT(*) FROM claims WHERE status='PENDING')")>0;}
    private long count(String sql) throws SQLException {try(Statement s=db.createStatement();ResultSet r=s.executeQuery(sql)) {return r.next()?r.getLong(1):0;}}
    String beginDebit(String sponsor,String target,long cents) throws SQLException {
        String id=UUID.randomUUID().toString();
        try(PreparedStatement p=db.prepareStatement("INSERT INTO entries VALUES(?,?,?,?, 'PENDING',NULL,?)")) {p.setString(1,id);p.setString(2,sponsor);p.setString(3,target);p.setLong(4,cents);p.setLong(5,System.currentTimeMillis());p.executeUpdate();} return id;
    }
    void finishDebit(String id,boolean applied) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("UPDATE entries SET status=? WHERE id=? AND status='PENDING'")) {p.setString(1,applied?"ACTIVE":"VOID");p.setString(2,id);if(p.executeUpdate()!=1) throw new SQLException("No pending debit: "+id);}
    }
    long activeTotal(String target) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("SELECT COALESCE(SUM(cents),0) FROM entries WHERE target=? AND status='ACTIVE'")) {p.setString(1,target);try(ResultSet r=p.executeQuery()) {return r.next()?r.getLong(1):0;}}
    }
    boolean inCooldown(String target,String killer,long since) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("SELECT 1 FROM claims WHERE target=? AND killer=? AND status='DONE' AND created>=? LIMIT 1")) {p.setString(1,target);p.setString(2,killer);p.setLong(3,since);try(ResultSet r=p.executeQuery()) {return r.next();}}
    }
    Claim beginClaim(String target,String killer) throws SQLException {
        db.setAutoCommit(false);
        try {
            long total=activeTotal(target); if(total==0) {db.rollback();return null;}
            String id=UUID.randomUUID().toString();
            try(PreparedStatement p=db.prepareStatement("INSERT INTO claims VALUES(?,?,?,?, 'PENDING',?)")) {p.setString(1,id);p.setString(2,target);p.setString(3,killer);p.setLong(4,total);p.setLong(5,System.currentTimeMillis());p.executeUpdate();}
            try(PreparedStatement p=db.prepareStatement("UPDATE entries SET status='LOCKED',claim_id=? WHERE target=? AND status='ACTIVE'")) {p.setString(1,id);p.setString(2,target);p.executeUpdate();}
            db.commit(); return new Claim(id,target,killer,total);
        } catch(SQLException e) {db.rollback();throw e;} finally {db.setAutoCommit(true);}
    }
    void finishClaim(String id,boolean applied) throws SQLException {
        db.setAutoCommit(false);
        try {
            try(PreparedStatement p=db.prepareStatement("UPDATE claims SET status=? WHERE id=? AND status='PENDING'")) {p.setString(1,applied?"DONE":"VOID");p.setString(2,id);if(p.executeUpdate()!=1) throw new SQLException("No pending claim: "+id);}
            try(PreparedStatement p=db.prepareStatement("UPDATE entries SET status=?,claim_id=? WHERE claim_id=? AND status='LOCKED'")) {p.setString(1,applied?"CLAIMED":"ACTIVE");if(applied)p.setString(2,id);else p.setNull(2,Types.VARCHAR);p.setString(3,id);p.executeUpdate();}
            db.commit();
        } catch(SQLException e) {db.rollback();throw e;} finally {db.setAutoCommit(true);}
    }
    Map<String,Long> totals() throws SQLException {
        Map<String,Long> map=new LinkedHashMap<>();try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT target,SUM(cents) AS total FROM entries WHERE status='ACTIVE' GROUP BY target ORDER BY total DESC LIMIT 45")) {while(r.next()) map.put(r.getString(1),r.getLong(2));}return map;
    }
    List<String> audit() throws SQLException {
        List<String> out=new ArrayList<>();
        try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT id,sponsor,target,cents FROM entries WHERE status='PENDING'")) {while(r.next()) out.add("debit "+r.getString(1)+" sponsor="+r.getString(2)+" target="+r.getString(3)+" cents="+r.getLong(4));}
        try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT id,killer,target,cents FROM claims WHERE status='PENDING'")) {while(r.next()) out.add("claim "+r.getString(1)+" killer="+r.getString(2)+" target="+r.getString(3)+" cents="+r.getLong(4));}
        return out;
    }
    boolean resolve(String id,boolean applied) throws SQLException {
        try(PreparedStatement p=db.prepareStatement("SELECT 1 FROM entries WHERE id=? AND status='PENDING'")) {p.setString(1,id);try(ResultSet r=p.executeQuery()) {if(r.next()) {finishDebit(id,applied);return true;}}}
        try(PreparedStatement p=db.prepareStatement("SELECT 1 FROM claims WHERE id=? AND status='PENDING'")) {p.setString(1,id);try(ResultSet r=p.executeQuery()) {if(r.next()) {finishClaim(id,applied);return true;}}} return false;
    }
    @Override public void close() throws SQLException {db.close();}
}
