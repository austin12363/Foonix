package org.foonix.core.database

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.model.AutoPlaylist
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.DspNodeConfig
import org.foonix.core.model.EncoderProfile
import org.foonix.core.model.FileOpMode
import org.foonix.core.model.FileOpPreset
import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.LyricsDocument
import org.foonix.core.model.LyricsLine
import org.foonix.core.model.Playlist
import org.foonix.core.model.QuickTagPreset
import org.foonix.core.model.RadioStation
import org.foonix.core.model.RunServicePreset
import org.foonix.core.model.ScrobbleEntry
import org.foonix.core.model.ScrobbleServiceType
import org.foonix.core.model.Track
import org.foonix.core.model.TrackStatistics
import org.foonix.core.model.WaveBarData

internal val dbJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    path = path,
    subsong = subsong,
    title = title,
    artists = artists,
    albumArtist = albumArtist,
    album = album,
    trackNumber = trackNumber,
    trackTotal = trackTotal,
    discNumber = discNumber,
    discTotal = discTotal,
    genres = genres,
    composer = composer,
    performer = performer,
    comment = comment,
    date = date,
    year = year,
    durationMs = durationMs,
    offsetMs = offsetMs,
    fileSize = fileSize,
    modifiedTimeMs = modifiedTimeMs,
    addedTimeMs = addedTimeMs,
    bitrate = bitrate,
    sampleRate = sampleRate,
    bitDepth = bitDepth,
    channels = channels,
    codec = codec,
    codecProfile = codecProfile,
    encoding = encoding,
    mimeType = mimeType,
    cuePath = cuePath,
    archivePath = archivePath,
    archiveEntry = archiveEntry,
    rating = rating,
    playCount = playCount,
    firstPlayedMs = firstPlayedMs,
    lastPlayedMs = lastPlayedMs,
    replayGainTrackGain = replayGainTrackGain,
    replayGainTrackPeak = replayGainTrackPeak,
    replayGainAlbumGain = replayGainAlbumGain,
    replayGainAlbumPeak = replayGainAlbumPeak,
    extraTags = extraTags,
    libraryId = libraryId,
    isEnabled = isEnabled,
)

fun Track.toEntity(): TrackEntity = TrackEntity(
    id = id,
    path = path,
    subsong = subsong,
    title = title,
    artists = artists,
    artistSearch = artists.joinToString(" "),
    albumArtist = albumArtist,
    album = album,
    trackNumber = trackNumber,
    trackTotal = trackTotal,
    discNumber = discNumber,
    discTotal = discTotal,
    genres = genres,
    genreSearch = genres.joinToString(" "),
    composer = composer,
    performer = performer,
    comment = comment,
    date = date,
    year = year,
    durationMs = durationMs,
    offsetMs = offsetMs,
    fileSize = fileSize,
    modifiedTimeMs = modifiedTimeMs,
    addedTimeMs = addedTimeMs,
    bitrate = bitrate,
    sampleRate = sampleRate,
    bitDepth = bitDepth,
    channels = channels,
    codec = codec,
    codecProfile = codecProfile,
    encoding = encoding,
    mimeType = mimeType,
    cuePath = cuePath,
    archivePath = archivePath,
    archiveEntry = archiveEntry,
    rating = rating,
    playCount = playCount,
    firstPlayedMs = firstPlayedMs,
    lastPlayedMs = lastPlayedMs,
    replayGainTrackGain = replayGainTrackGain,
    replayGainTrackPeak = replayGainTrackPeak,
    replayGainAlbumGain = replayGainAlbumGain,
    replayGainAlbumPeak = replayGainAlbumPeak,
    extraTags = extraTags,
    libraryId = libraryId,
    isEnabled = isEnabled,
)

fun LibraryDirEntity.toDomain(): LibraryDirectory = LibraryDirectory(
    id = id, name = name, path = path, treeUri = treeUri, isSaf = isSaf,
    isEnabled = isEnabled, watchEnabled = watchEnabled,
    lastScannedMs = lastScannedMs, trackCount = trackCount,
)

fun LibraryDirectory.toEntity(): LibraryDirEntity = LibraryDirEntity(
    id = id, name = name, path = path, treeUri = treeUri, isSaf = isSaf,
    isEnabled = isEnabled, watchEnabled = watchEnabled,
    lastScannedMs = lastScannedMs, trackCount = trackCount,
)

fun PlaylistEntity.toDomain(trackCount: Int = 0, totalDurationMs: Long = 0L): Playlist = Playlist(
    id = id, name = name, index = index, isAuto = isAuto, isLocked = isLocked,
    trackCount = trackCount, totalDurationMs = totalDurationMs,
    createdAtMs = createdAtMs, updatedAtMs = updatedAtMs,
)

fun AutoPlaylistEntity.toDomain(): AutoPlaylist = AutoPlaylist(
    playlistId = playlistId, name = name, query = query, sortQuery = sortQuery,
    limit = limit, forceSorted = forceSorted, lastEvaluatedMs = lastEvaluatedMs,
)

fun AutoPlaylist.toEntity(): AutoPlaylistEntity = AutoPlaylistEntity(
    playlistId = playlistId, name = name, query = query, sortQuery = sortQuery,
    limit = limit, forceSorted = forceSorted, lastEvaluatedMs = lastEvaluatedMs,
)

fun PlaybackStatsEntity.toDomain(): TrackStatistics = TrackStatistics(
    trackKey = trackKey, playCount = playCount, rating = rating,
    firstPlayedMs = firstPlayedMs, lastPlayedMs = lastPlayedMs, addedTimeMs = addedTimeMs,
)

fun DspChainEntity.toDomain(): DspChainConfig = DspChainConfig(
    id = id, name = name, enabled = enabled,
    nodes = runCatching { dbJson.decodeFromString<List<DspNodeConfig>>(nodesJson) }.getOrDefault(emptyList()),
    updatedAtMs = updatedAtMs,
)

fun DspChainConfig.toEntity(): DspChainEntity = DspChainEntity(
    id = id, name = name, enabled = enabled,
    nodesJson = dbJson.encodeToString(nodes),
    updatedAtMs = updatedAtMs,
)

fun EncoderProfileEntity.toDomain(): EncoderProfile = EncoderProfile(
    id = id, name = name, codec = codec, container = container, extension = extension,
    isLossless = isLossless, bitrateKbps = bitrateKbps, qualityLevel = qualityLevel,
    sampleRateHz = sampleRateHz, bitDepth = bitDepth, channels = channels,
    vbr = vbr, extraArgs = extraArgs, isBuiltIn = isBuiltIn,
)

fun EncoderProfile.toEntity(): EncoderProfileEntity = EncoderProfileEntity(
    id = id, name = name, codec = codec, container = container, extension = extension,
    isLossless = isLossless, bitrateKbps = bitrateKbps, qualityLevel = qualityLevel,
    sampleRateHz = sampleRateHz, bitDepth = bitDepth, channels = channels,
    vbr = vbr, extraArgs = extraArgs, isBuiltIn = isBuiltIn,
)

fun WaveformCacheEntity.toDomain(): WaveBarData = WaveBarData(
    trackKey = trackKey, sampleCount = sampleCount, minPeaks = minPeaks,
    maxPeaks = maxPeaks, rmsPeaks = rmsPeaks, durationMs = durationMs,
    generatedAtMs = generatedAtMs,
)

fun WaveBarData.toEntity(): WaveformCacheEntity = WaveformCacheEntity(
    trackKey = trackKey, sampleCount = sampleCount, minPeaks = minPeaks,
    maxPeaks = maxPeaks, rmsPeaks = rmsPeaks, durationMs = durationMs,
    generatedAtMs = generatedAtMs,
)

fun LyricsCacheEntity.toDomain(): LyricsDocument = LyricsDocument(
    trackKey = trackKey, title = title, artist = artist, source = source,
    isSynced = isSynced, offsetMs = offsetMs, rawText = rawText,
    lines = runCatching { dbJson.decodeFromString<List<LyricsLine>>(linesJson) }.getOrDefault(emptyList()),
    fetchedAtMs = fetchedAtMs,
)

fun LyricsDocument.toEntity(): LyricsCacheEntity = LyricsCacheEntity(
    trackKey = trackKey, title = title, artist = artist, source = source,
    isSynced = isSynced, offsetMs = offsetMs, rawText = rawText,
    linesJson = dbJson.encodeToString(lines),
    fetchedAtMs = fetchedAtMs,
)

fun ScrobbleQueueEntity.toDomain(): ScrobbleEntry = ScrobbleEntry(
    id = id,
    service = runCatching { ScrobbleServiceType.valueOf(service) }.getOrDefault(ScrobbleServiceType.LAST_FM),
    artist = artist, title = title, album = album, albumArtist = albumArtist,
    trackNumber = trackNumber, durationSeconds = durationSeconds,
    timestampSeconds = timestampSeconds, attempts = attempts, lastError = lastError,
)

fun ScrobbleEntry.toEntity(): ScrobbleQueueEntity = ScrobbleQueueEntity(
    id = id, service = service.name, artist = artist, title = title, album = album,
    albumArtist = albumArtist, trackNumber = trackNumber, durationSeconds = durationSeconds,
    timestampSeconds = timestampSeconds, attempts = attempts, lastError = lastError,
)

fun RadioFavoriteEntity.toDomain(): RadioStation = RadioStation(
    id = id, name = name, streamUrl = streamUrl, homepageUrl = homepageUrl,
    faviconUrl = faviconUrl, country = country, language = language, tags = tags,
    codec = codec, bitrateKbps = bitrateKbps, isFavorite = true, lastPlayedMs = lastPlayedMs,
)

fun RadioStation.toEntity(): RadioFavoriteEntity = RadioFavoriteEntity(
    id = id, name = name, streamUrl = streamUrl, homepageUrl = homepageUrl,
    faviconUrl = faviconUrl, country = country, language = language, tags = tags,
    codec = codec, bitrateKbps = bitrateKbps, lastPlayedMs = lastPlayedMs,
)

fun CustomLayoutEntity.toDomain(): FylLayout = FylLayout(
    id = id, name = name, description = description, isBuiltIn = isBuiltIn,
    root = dbJson.decodeFromString<FylWidgetNode>(rootJson),
    updatedAtMs = updatedAtMs,
)

fun FylLayout.toEntity(): CustomLayoutEntity = CustomLayoutEntity(
    id = id, name = name, description = description, isBuiltIn = isBuiltIn,
    rootJson = dbJson.encodeToString(root),
    updatedAtMs = updatedAtMs,
)

fun QuickTagPresetEntity.toDomain(): QuickTagPreset = QuickTagPreset(
    id = id, name = name, tagField = tagField, values = values,
    appendMode = appendMode, sortOrder = sortOrder,
)

fun QuickTagPreset.toEntity(): QuickTagPresetEntity = QuickTagPresetEntity(
    id = id, name = name, tagField = tagField, values = values,
    appendMode = appendMode, sortOrder = sortOrder,
)

fun FileOpPresetEntity.toDomain(): FileOpPreset = FileOpPreset(
    id = id, name = name,
    mode = runCatching { FileOpMode.valueOf(mode) }.getOrDefault(FileOpMode.RENAME),
    destinationDir = destinationDir, filenamePattern = filenamePattern,
    moveEntireFolder = moveEntireFolder, removeEmptyFolders = removeEmptyFolders,
    replaceIllegalChars = replaceIllegalChars,
)

fun FileOpPreset.toEntity(): FileOpPresetEntity = FileOpPresetEntity(
    id = id, name = name, mode = mode.name, destinationDir = destinationDir,
    filenamePattern = filenamePattern, moveEntireFolder = moveEntireFolder,
    removeEmptyFolders = removeEmptyFolders, replaceIllegalChars = replaceIllegalChars,
)

fun RunServicePresetEntity.toDomain(): RunServicePreset = RunServicePreset(
    id = id, name = name, actionType = actionType, targetTemplate = targetTemplate,
    description = description, usePerTrack = usePerTrack,
)

fun RunServicePreset.toEntity(): RunServicePresetEntity = RunServicePresetEntity(
    id = id, name = name, actionType = actionType, targetTemplate = targetTemplate,
    description = description, usePerTrack = usePerTrack,
)
