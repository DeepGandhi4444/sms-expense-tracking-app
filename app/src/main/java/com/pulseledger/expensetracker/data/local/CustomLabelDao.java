package com.pulseledger.expensetracker.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface CustomLabelDao {
    @Query("SELECT * FROM custom_labels ORDER BY isSystemDefault DESC, name ASC")
    LiveData<List<CustomLabelEntity>> observeAll();

    @Query("SELECT * FROM custom_labels ORDER BY isSystemDefault DESC, name ASC")
    List<CustomLabelEntity> getAllSync();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insert(CustomLabelEntity label);

    @Query("SELECT COUNT(*) FROM custom_labels")
    int countSync();
}
