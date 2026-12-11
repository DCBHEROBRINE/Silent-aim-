package com.brineland.wildwest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BountyStoreTest {
    @Test void escrowAndJournalSurviveUncertainResults() throws Exception {
        try(var store=new BountyStore("jdbc:sqlite::memory:")) {
            String a=store.beginDebit("a","target",1200); assertTrue(store.pending());
            store.finishDebit(a,true); assertFalse(store.pending());
            String b=store.beginDebit("b","target",800); store.finishDebit(b,true);
            assertEquals(2000,store.activeTotal("target"));
            var claim=store.beginClaim("target","hunter"); assertEquals(2000,claim.cents()); assertTrue(store.pending());
            assertEquals(0,store.activeTotal("target")); assertNull(store.beginClaim("target","other"));
            store.finishClaim(claim.id(),false); assertEquals(2000,store.activeTotal("target")); assertFalse(store.pending());
            claim=store.beginClaim("target","hunter"); store.finishClaim(claim.id(),true);
            assertEquals(0,store.activeTotal("target")); assertTrue(store.inCooldown("target","hunter",0));
        }
    }
    @Test void administratorsCanResolvePendingDebit() throws Exception {
        try(var store=new BountyStore("jdbc:sqlite::memory:")) {
            String id=store.beginDebit("a","b",100); assertEquals(1,store.audit().size());
            assertTrue(store.resolve(id,true)); assertFalse(store.pending()); assertEquals(100,store.activeTotal("b"));
            assertFalse(store.resolve(id,true));
        }
    }
}
