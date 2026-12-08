package com.pulseledger.expensetracker.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface PayeeRuleDao {
    @Query("SELECT * FROM payee_rules ORDER BY updatedAtMs DESC")
    LiveData<List<PayeeRuleEntity>> observeAll();

    @Query("SELECT * FROM payee_rules")
    List<PayeeRuleEntity> getAllSync();

    @Query("SELECT * FROM payee_rules WHERE normalizedPayeeKey = :key LIMIT 1")
    PayeeRuleEntity findByKeySync(String key);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(PayeeRuleEntity rule);

    @Query("DELETE FROM payee_rules WHERE normalizedPayeeKey = :key")
    void deleteByKey(String key);

    @Query("DELETE FROM payee_rules")
    void deleteAll();
}
