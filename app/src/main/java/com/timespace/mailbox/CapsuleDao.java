package com.timespace.mailbox;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import java.util.List;

@Dao
public interface CapsuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertCapsules(List<CapsuleEntity> capsules);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertReplies(List<CapsuleReplyEntity> replies);

    @Query("SELECT * FROM capsules WHERE serverUrl = :serverUrl AND userId = :userId ORDER BY createdAt DESC")
    List<CapsuleEntity> capsules(String serverUrl, long userId);

    @Query("SELECT * FROM capsules WHERE serverUrl = :serverUrl AND userId = :userId AND id = :id LIMIT 1")
    CapsuleEntity capsule(String serverUrl, long userId, long id);

    @Query("SELECT * FROM capsule_replies WHERE serverUrl = :serverUrl AND userId = :userId AND capsuleId = :capsuleId ORDER BY createdAt ASC")
    List<CapsuleReplyEntity> replies(String serverUrl, long userId, long capsuleId);

    @Query("DELETE FROM capsules WHERE serverUrl = :serverUrl AND userId = :userId AND id = :id")
    void deleteCapsule(String serverUrl, long userId, long id);

    @Query("DELETE FROM capsule_replies WHERE serverUrl = :serverUrl AND userId = :userId AND capsuleId = :capsuleId")
    void deleteReplies(String serverUrl, long userId, long capsuleId);

    @Query("DELETE FROM capsules WHERE serverUrl = :serverUrl AND userId = :userId")
    void clearCapsules(String serverUrl, long userId);

    @Query("DELETE FROM capsule_replies WHERE serverUrl = :serverUrl AND userId = :userId")
    void clearReplies(String serverUrl, long userId);
}