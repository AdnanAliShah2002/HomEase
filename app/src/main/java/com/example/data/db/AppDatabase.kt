package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        ServiceRequestEntity::class,
        JobOfferEntity::class,
        JobRatingEntity::class,
        ServiceCategoryEntity::class,
        ProviderLocationEntity::class,
        JobMessageEntity::class,
        CallLogEntity::class
    ],
    version = 17,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun serviceRequestDao(): ServiceRequestDao
    abstract fun jobOfferDao(): JobOfferDao
    abstract fun jobRatingDao(): JobRatingDao
    abstract fun serviceCategoryDao(): ServiceCategoryDao
    abstract fun providerLocationDao(): ProviderLocationDao
    abstract fun jobMessageDao(): JobMessageDao
    abstract fun callLogDao(): CallLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE service_requests ADD COLUMN cancelledBy TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN cancellationReason TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN cancelledAt INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_service_requests_status ON service_requests(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_service_requests_customerPhone ON service_requests(customerPhone)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_service_requests_selectedProviderPhone ON service_requests(selectedProviderPhone)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_service_requests_remoteId ON service_requests(remoteId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_job_offers_requestId ON job_offers(requestId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_job_offers_providerPhone ON job_offers(providerPhone)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_job_offers_status ON job_offers(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_job_messages_jobId ON job_messages(jobId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_job_messages_createdAtEpochMs ON job_messages(createdAtEpochMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_call_logs_jobId ON call_logs(jobId)")
            }
        }

        val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE service_requests ADD COLUMN bookingType TEXT NOT NULL DEFAULT 'custom_quote'")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN diagnosticFeeRs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN quotedRepairPriceRs INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN quoteApprovedAt INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE service_requests ADD COLUMN urgencyLevel TEXT NOT NULL DEFAULT 'STANDARD'")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN preferredSchedule TEXT NOT NULL DEFAULT 'Today, ASAP'")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN assetName TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_14_15 = object : androidx.room.migration.Migration(14, 15) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE service_requests ADD COLUMN dispatchMode TEXT NOT NULL DEFAULT 'compare_offers'")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN requestedDateIso TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN preferredTimeWindow TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN scheduleFlexibility TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN isSafetySensitive INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN relatedPriorJobId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN priorServiceContext TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN distanceKm REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE service_requests ADD COLUMN proximitySource TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN proposedAvailability TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN isSamePrice INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN proximitySource TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_15_16 = object : androidx.room.migration.Migration(15, 16) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE service_requests ADD COLUMN priorHistoryOptedOut INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_16_17 = object : androidx.room.migration.Migration(16, 17) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE job_offers ADD COLUMN negotiationState TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN homeaseCounterPriceRs INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN homeaseCounteredAt TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE job_offers ADD COLUMN homeaseCounterPolicyId TEXT DEFAULT NULL")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "homease_database"
                )
                .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17)
                .fallbackToDestructiveMigration(true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
