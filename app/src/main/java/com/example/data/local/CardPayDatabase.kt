package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.CardPayDao
import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentTransactionEntity

@Database(
    entities = [
        CreditCardEntity::class,
        CreditCardBillEntity::class,
        PaymentTransactionEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(CardPayConverters::class)
abstract class CardPayDatabase : RoomDatabase() {
    abstract fun cardPayDao(): CardPayDao

    companion object {
        @Volatile
        private var INSTANCE: CardPayDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN dueDayOfMonth INTEGER")
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN dueDayRangeStart INTEGER")
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN dueDayRangeEnd INTEGER")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN billGenDayOfMonth INTEGER")
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN billGenDayRangeStart INTEGER")
                db.execSQL("ALTER TABLE credit_cards ADD COLUMN billGenDayRangeEnd INTEGER")
            }
        }

        fun getInstance(context: Context): CardPayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CardPayDatabase::class.java,
                    "cardpay_offline.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
