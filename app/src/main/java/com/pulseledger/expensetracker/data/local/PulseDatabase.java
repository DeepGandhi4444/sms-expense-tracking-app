package com.pulseledger.expensetracker.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.util.concurrent.Executors;

@Database(
        entities = {TransactionEntity.class, PayeeRuleEntity.class, CustomLabelEntity.class},
        version = 2,
        exportSchema = false
)
public abstract class PulseDatabase extends RoomDatabase {

    private static volatile PulseDatabase INSTANCE;

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE transactions ADD COLUMN trashedAtEpochMs INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE transactions ADD COLUMN fullAlertMessage TEXT");
            db.execSQL("ALTER TABLE transactions ADD COLUMN alertRole TEXT NOT NULL DEFAULT 'BANK_ACTUAL'");
            db.execSQL("ALTER TABLE transactions ADD COLUMN mergedAlertMessages TEXT");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_isTrashed ON transactions (isTrashed)");
        }
    };

    public abstract TransactionDao transactionDao();
    public abstract PayeeRuleDao payeeRuleDao();
    public abstract CustomLabelDao customLabelDao();

    public static PulseDatabase getInstance(@NonNull Context context) {
        if (INSTANCE == null) {
            synchronized (PulseDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    PulseDatabase.class,
                                    "pulse_ledger.db"
                            )
                            .addMigrations(MIGRATION_1_2)
                            .addCallback(new Callback() {
                                @Override
                                public void onCreate(@NonNull SupportSQLiteDatabase db) {
                                    super.onCreate(db);
                                    Executors.newSingleThreadExecutor().execute(() -> {
                                        PulseDatabase database = getInstance(context);
                                        seedDefaultLabels(database.customLabelDao());
                                    });
                                }
                            })
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    public static void seedDefaultLabels(CustomLabelDao labelDao) {
        String[][] defaults = {
                {"Casual Spending", "#E11D48"},
                {"Investment", "#7C3AED"},
                {"Essential", "#059669"},
                {"Bills & Fixed", "#2563EB"},
                {"Friends & Family", "#EA580C"},
                {"Reimbursable", "#0D9488"},
                {"Earning", "#16A34A"}
        };
        for (String[] item : defaults) {
            CustomLabelEntity label = new CustomLabelEntity();
            label.name = item[0];
            label.colorHex = item[1];
            label.isSystemDefault = true;
            labelDao.insert(label);
        }
    }
}
