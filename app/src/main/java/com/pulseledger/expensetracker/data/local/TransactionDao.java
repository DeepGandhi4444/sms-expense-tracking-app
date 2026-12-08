package com.pulseledger.expensetracker.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE isTrashed = 0 ORDER BY timestampEpochMs DESC")
    LiveData<List<TransactionEntity>> observeAll();

    @Query("SELECT * FROM transactions WHERE isTrashed = 0 ORDER BY timestampEpochMs DESC")
    List<TransactionEntity> getAllSync();

    @Query("SELECT * FROM transactions WHERE isTrashed = 1 ORDER BY trashedAtEpochMs DESC, timestampEpochMs DESC")
    LiveData<List<TransactionEntity>> observeTrashed();

    @Query("SELECT * FROM transactions WHERE isTrashed = 1 ORDER BY trashedAtEpochMs DESC, timestampEpochMs DESC")
    List<TransactionEntity> getTrashedSync();

    @Query("SELECT * FROM transactions WHERE isTrashed = 0 AND timestampEpochMs >= :startMs AND timestampEpochMs <= :endMs ORDER BY timestampEpochMs DESC")
    LiveData<List<TransactionEntity>> observeInRange(long startMs, long endMs);

    @Query("SELECT * FROM transactions WHERE isTrashed = 0 AND timestampEpochMs >= :startMs AND timestampEpochMs <= :endMs ORDER BY timestampEpochMs DESC")
    List<TransactionEntity> getInRangeSync(long startMs, long endMs);

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    TransactionEntity getByIdSync(long id);

    @Query("SELECT * FROM transactions WHERE source != 'MANUAL' AND isTrashed = 0 ORDER BY timestampEpochMs DESC")
    List<TransactionEntity> getAutoTransactionsSync();

    @Query("SELECT * FROM transactions WHERE type = :type AND amountMinor = :amountMinor AND currencyCode = :currencyCode AND timestampEpochMs >= :minTs AND timestampEpochMs <= :maxTs")
    List<TransactionEntity> findNearDuplicatesSync(String type, long amountMinor, String currencyCode, long minTs, long maxTs);

    @Query("SELECT * FROM transactions WHERE dedupKey = :dedupKey LIMIT 1")
    TransactionEntity findByDedupKeySync(String dedupKey);

    @Query("SELECT COUNT(*) FROM transactions WHERE isTrashed = 0")
    int countSync();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(TransactionEntity entity);

    @Update
    void update(TransactionEntity entity);

    @Query("UPDATE transactions SET isTrashed = 1, trashedAtEpochMs = :trashedAtMs WHERE id = :id")
    void moveToTrash(long id, long trashedAtMs);

    @Query("UPDATE transactions SET isTrashed = 0, trashedAtEpochMs = 0 WHERE id = :id")
    void restoreFromTrash(long id);

    @Query("DELETE FROM transactions WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM transactions WHERE isTrashed = 0")
    void deleteNonTrashed();

    @Query("DELETE FROM transactions WHERE isTrashed = 1")
    void deleteTrashed();

    @Query("DELETE FROM transactions")
    void deleteAll();
}
