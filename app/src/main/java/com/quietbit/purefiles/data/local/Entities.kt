package com.quietbit.purefiles.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.quietbit.purefiles.domain.model.NetworkProfile
import com.quietbit.purefiles.domain.model.RemoteProtocol

@Entity(tableName = "favorite_files")
data class FavoriteFileEntity(
    @PrimaryKey val path: String,
    val name: String,
    val isDirectory: Boolean,
    val addedAt: Long
)

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey val path: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val accessedAt: Long
)

@Entity(tableName = "network_profiles")
data class NetworkProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val protocol: String,
    val host: String,
    val port: Int,
    val shareOrBasePath: String,
    val username: String,
    val password: String,
    val createdAt: Long
) {
    fun toDomain(): NetworkProfile = NetworkProfile(
        id = id,
        displayName = displayName,
        protocol = runCatching { RemoteProtocol.valueOf(protocol) }.getOrDefault(RemoteProtocol.SMB),
        host = host,
        port = port,
        shareOrBasePath = shareOrBasePath,
        username = username,
        password = password,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(profile: NetworkProfile): NetworkProfileEntity = NetworkProfileEntity(
            id = profile.id,
            displayName = profile.displayName,
            protocol = profile.protocol.name,
            host = profile.host,
            port = profile.port,
            shareOrBasePath = profile.shareOrBasePath,
            username = profile.username,
            password = profile.password,
            createdAt = profile.createdAt
        )
    }
}
