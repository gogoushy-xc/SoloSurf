package com.xichen.yoru.player

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

private val DECODER_CODES = setOf(
    PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
)

private val PARSER_CODES = setOf(
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
)

private val IO_CODES = setOf(
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
    PlaybackException.ERROR_CODE_TIMEOUT
)

/** 解码器缺失：这类文件能解析，但本机没有对应的硬/软解码器。 */
fun isDecoderFailure(e: PlaybackException): Boolean = e.errorCode in DECODER_CODES

/**
 * 错误码到一句话的翻译。目标是让用户知道下一步该做什么，而不是看到一串 ExoPlayer 术语。
 */
fun describePlaybackError(e: PlaybackException, fileName: String): String {
    val causeNames = generateSequence<Throwable>(e) { it.cause }
        .map { it.javaClass.simpleName }
        .toList()
    return when {
        e.errorCode in DECODER_CODES ->
            "这台设备缺少「$fileName」需要的解码器（多见于 MPEG-2 视频、AC-3/E-AC-3、DTS 音轨）。" +
                "可以在播放器里换一条音轨，或让系统播放器代播。"
        e.errorCode in PARSER_CODES || causeNames.contains("UnrecognizedInputFormatException") ->
            "认不出「$fileName」的封装格式：Media3 不支持 FLV/WMV/ISO 这类容器，TS 也可能被截断或加了额外包头。"
        e.errorCode in IO_CODES ->
            "读取文件失败，可能是 NAS 连接断开、被占用或权限不足。"
        else ->
            e.message ?: "无法播放「$fileName」"
    }
}

/**
 * 音轨解码不了时，先禁掉音频再试一次：多数广播 TS 的画面本身是能解的，
 * 静音继续播比整条播不了有用得多。调用方需要自己保证只重试一次。
 */
@UnstableApi
fun retryWithoutAudio(player: Player) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
        .build()
    player.prepare()
    player.play()
}

/** 换片或停播时恢复被静音重试禁掉的音频轨，避免单例播放器后续视频全部静音。 */
@UnstableApi
fun restoreAudioTrack(player: Player) {
    val params = player.trackSelectionParameters
    val audioDisabled = C.TRACK_TYPE_AUDIO in params.disabledTrackTypes
    val hasAudioOverride = params.overrides.values.any { it.type == C.TRACK_TYPE_AUDIO }
    if (!audioDisabled && !hasAudioOverride) return
    player.trackSelectionParameters = params.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        .build()
}
