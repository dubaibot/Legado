package io.legado.app.ui.widget.icons

/**
 * 首页 / 发现页 / 播放页三页图标的唯一单线 SVG 规格。
 *
 * 图标以 24x24 viewport、fill="none"、stroke="#fff"、基准线宽 [BASE_STROKE_DP] = 1.5dp
 * 的单线路径为主，粗细只由唯一的 strokeWidth 决定；个别图标（如经典刷新的实心箭头）
 * 以完整 SVG 保留内部显式声明的填充部分。
 */
object SingleLineIcons {
    const val VIEWPORT = 24f
    const val BASE_STROKE_DP = 1.5f

    val HOME_IDS: List<String> = listOf(
        "ic_cfg_source",
        "ic_topbar_search",
        "ic_moon",
        "ic_daytime",
        "ic_import",
        "ic_topbar_more",
        "ic_home_shelf",
        "ic_m_add",
    )
    val DISCOVER_IDS: List<String> = listOf(
        "ic_topbar_arrow_back",
        "ic_topbar_arrow_drop",
        "ic_topbar_refresh",
        "ic_topbar_search",
        "ic_topbar_person",
        "ic_topbar_tune",
        "ic_star_border",
        "ic_topbar_more",
    )
    val PLAYER_IDS: List<String> = listOf(
        "ic_play_mode_list_end_stop",
        "ic_play_mode_list_loop",
        "ic_play_mode_random",
        "ic_play_mode_single_loop",
        "ic_player_back",
        "ic_player_close",
        "ic_player_danmaku",
        "ic_player_danmaku_off",
        "ic_player_download",
        "ic_player_episodes",
        "ic_player_float",
        "ic_player_fullscreen",
        "ic_player_fullscreen_exit",
        "ic_player_intro",
        "ic_player_lock",
        "ic_player_menu",
        "ic_player_mute",
        "ic_player_outro",
        "ic_player_pause",
        "ic_player_play",
        "ic_player_ratio_auto",
        "ic_player_rotate",
        "ic_player_route_swap",
        "ic_player_skip_next",
        "ic_player_skip_previous",
        "ic_player_speed",
        "ic_player_star",
        "ic_player_star_border",
        "ic_player_unlock",
        "ic_player_unmute",
        "ic_video_episodes",
        "ic_video_quality",
        "ic_video_ratio",
    )

    val ALL_IDS: List<String> = (HOME_IDS + DISCOVER_IDS + PLAYER_IDS).distinct()

    /** 完整 SVG 文本，供编辑器与自定义 path 解析保持同一口径；本身已是完整 SVG 的图标原样返回 */
    fun svg(id: String): String? = PATHS[id]?.let {
        if (it.trimStart().startsWith("<")) it
        else """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="$it"/></svg>"""
    }

    fun path(id: String): String? = PATHS[id]

    private val PATHS: Map<String, String> = mapOf(
        "ic_cfg_source" to "M12,6.5C10.2,5.2 7.8,4.6 4.5,4.8V17.2C7.8,17 10.2,17.6 12,18.9C13.8,17.6 16.2,17 19.5,17.2V4.8C16.2,4.6 13.8,5.2 12,6.5ZM12,6.5V18.9",
        "ic_moon" to "M20,14.5A8.5,8.5 0 0 1,9.5,4A8.5,8.5 0 1 0,20,14.5Z",
        "ic_daytime" to "M12,7a5,5 0 1 1,0 10a5,5 0 1 1,0 -10M12,2v2M12,20v2M2,12h2M20,12h2M4.9,4.9l1.4,1.4M17.7,17.7l1.4,1.4M19.1,4.9l-1.4,1.4M6.3,17.7l-1.4,1.4",
        "ic_import" to "M2,9V2H21V22H13M2,17H11M7,13.5L11,17L7,20.5",
        "ic_home_shelf" to "M4.3,6.3h3.1v13.7H4.3z M10.6,3.9h3.7v16.1h-3.7z M16.9,5.5h3.7v14.5h-3.7z",
        "ic_m_add" to "M12,3V21M3,12H21",
        "ic_topbar_arrow_back" to "M20,12H5m0,0l6,-6m-6,6l6,6",
        "ic_topbar_arrow_drop" to "M3,7.5L12,16.5L21,7.5",
        // 经典刷新图标：描边大弧 + 实心箭头（完整 SVG，保留自身的填充 / 描边声明）
        "ic_topbar_refresh" to "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"#fff\" stroke-width=\"1.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\">" +
            "<path d=\"M11,2.5A9.5,9.5 0 1 0,19.5,19.5\"/>" +
            "<path d=\"M16.5,9L18.5,7H21.5V10.5H16.5Z\" fill=\"#fff\" stroke=\"none\"/></svg>",
        "ic_topbar_search" to "M9,1.5a7.5,7.5 0,1 1,0 15a7.5,7.5 0,1 1,0 -15M14.5,14.5L21,21",
        "ic_topbar_person" to "M12,6.8m-4,0a4,4 0,1 1,8 0a4,4 0,1 1,-8 0M5,21V17.5A4.5,4.5 0 0 1,9.5 13H14.5A4.5,4.5 0 0 1,19 17.5V21",
        "ic_topbar_tune" to "M2,4H13M19,4H22M16,1V7M2,12H4.5M9,12H22M6.5,9V15M2,19.5H9.5M14.5,19.5H22M12,16.5V22.5",
        "ic_star_border" to "M12,3.2L14.9,9.1L21.4,10.0L16.7,14.6L17.8,21.1L12,18.0L6.2,21.1L7.3,14.6L2.6,10.0L9.1,9.1Z",
        "ic_topbar_more" to "M12,5.5m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0M12,12m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0M12,18.5m-1.5,0a1.5,1.5 0,1 1,3 0a1.5,1.5 0,1 1,-3 0",
        "ic_play_mode_list_end_stop" to "M20.5,12a8.5,8.5 0 1 1,-2.5,-6 M20.5,3v4.5H16 M10,9.5h4v5h-4z",
        "ic_play_mode_list_loop" to "M20.5,12a8.5,8.5 0 1 1,-2.5,-6 M20.5,3v4.5H16 M8,10h8M8,14h8",
        "ic_play_mode_random" to "M3,7h3c3,0 4,10 8,10h4 M17,14l3,3-3,3 M3,17h3c2,0 3,-2.5 4,-4.5 M16,7h4M17,4l3,3-3,3",
        "ic_play_mode_single_loop" to "M20.5,12a8.5,8.5 0 1 1,-2.5,-6 M20.5,3v4.5H16 M11,10.5l1.5,-1.5v6 M10,15h4",
        "ic_player_back" to "M19,12H5M11,5.5L4.5,12L11,18.5",
        "ic_player_close" to "M6,6L18,18M18,6L6,18",
        "ic_player_danmaku" to "M4,2.5H20A2,2 0 0 1,22 4.5V16.5A2,2 0 0 1,20 18.5H9L5,21.5V18.5H4A2,2 0 0 1,2 16.5V4.5A2,2 0 0 1,4 2.5Z M6,7H16M6,11H12M6,15H18",
        "ic_player_danmaku_off" to "M4,2.5H20A2,2 0 0 1,22 4.5V16.5A2,2 0 0 1,20 18.5H9L5,21.5V18.5H4A2,2 0 0 1,2 16.5V4.5A2,2 0 0 1,4 2.5Z M6,7H16M6,11H12M6,15H18 M3,3L21,21",
        "ic_player_download" to "M12,3.5V17M6.5,11.5L12,17L17.5,11.5 M3,20H21",
        "ic_player_episodes" to "M4,6m-0.75,0a0.75,0.75 0 1 0,1.5 0a0.75,0.75 0 1 0,-1.5 0M4,12m-0.75,0a0.75,0.75 0 1 0,1.5 0a0.75,0.75 0 1 0,-1.5 0M4,18m-0.75,0a0.75,0.75 0 1 0,1.5 0a0.75,0.75 0 1 0,-1.5 0 M9,6H20M9,12H20M9,18H20",
        "ic_player_float" to "M3,3.5H21V20.5H3Z M11.5,12H20.5V20.5H11.5Z",
        "ic_player_fullscreen" to "M4.5,2.5H19.5A2,2 0 0 1,21.5 4.5V19.5A2,2 0 0 1,19.5 21.5H4.5A2,2 0 0 1,2.5 19.5V4.5A2,2 0 0 1,4.5 2.5Z M7,11V7H11 M13,17H17V13",
        "ic_player_fullscreen_exit" to "M4.5,2.5H19.5A2,2 0 0 1,21.5 4.5V19.5A2,2 0 0 1,19.5 21.5H4.5A2,2 0 0 1,2.5 19.5V4.5A2,2 0 0 1,4.5 2.5Z M7,7L11,11 M13,13L17,17",
        "ic_player_intro" to "M6,5V19 M9,5.5L19,12L9,18.5Z",
        "ic_player_lock" to "M5.5,11H18.5A1.5,1.5 0 0 1,20 12.5V18.5A1.5,1.5 0 0 1,18.5 20H5.5A1.5,1.5 0 0 1,4 18.5V12.5A1.5,1.5 0 0 1,5.5 11Z M8,11V7.5A4,4 0 0 1,16 7.5V11M12,15.5V17.5",
        "ic_player_menu" to "M4,7H20M4,12H20M4,17H20",
        "ic_player_mute" to "M11,5L6.5,9H3V15H6.5L11,19V5Z M4,4L20,20",
        "ic_player_outro" to "M18,5V19 M5,5.5L15,12L5,18.5Z",
        "ic_player_pause" to "M8.5,5V19M15.5,5V19",
        "ic_player_play" to "M8,5L19,12L8,19Z",
        "ic_player_ratio_auto" to "M4,5.5H20A1.5,1.5 0 0 1,21.5 7V17A1.5,1.5 0 0 1,20 18.5H4A1.5,1.5 0 0 1,2.5 17V7A1.5,1.5 0 0 1,4 5.5Z M12,12m-2,0a2,2 0 1 0,4 0a2,2 0 1 0,-4 0",
        "ic_player_rotate" to "M21,12A9,9 0 1 1,12 3C14.52,3 16.93,4 18.74,5.74L21,8M21,3V8H16",
        "ic_player_route_swap" to "M4,8.5H19.5M16,5L19.5,8.5L16,12M20,15.5H4.5M8,12L4.5,15.5L8,19",
        "ic_player_skip_next" to "M6,5.5L15.5,12L6,18.5Z M18,5V19",
        "ic_player_skip_previous" to "M6,5V19 M18,5.5L8.5,12L18,18.5Z",
        "ic_player_speed" to "M4,6L10.5,12L4,18M11.5,6L18,12L11.5,18",
        "ic_player_star" to "M12,3.2L14.9,9.1L21.4,10L16.7,14.6L17.8,21.1L12,18L6.2,21.1L7.3,14.6L2.6,10L9.1,9.1Z",
        "ic_player_star_border" to "M12,3.2L14.9,9.1L21.4,10L16.7,14.6L17.8,21.1L12,18L6.2,21.1L7.3,14.6L2.6,10L9.1,9.1Z",
        "ic_player_unlock" to "M5.5,11H18.5A1.5,1.5 0 0 1,20 12.5V18.5A1.5,1.5 0 0 1,18.5 20H5.5A1.5,1.5 0 0 1,4 18.5V12.5A1.5,1.5 0 0 1,5.5 11Z M8,11V7.5A4,4 0 0 1,16 7.5M12,15.5V17.5",
        "ic_player_unmute" to "M11,5L6.5,9H3V15H6.5L11,19V5Z M15.5,9.5A4,4 0 0 1,15.5 14.5M18.5,7A8,8 0 0 1,18.5 17",
        "ic_video_episodes" to "M4,4.5h3v3H4z M10,6h10 M4,10.5h3v3H4z M10,12h10 M4,16.5h3v3H4z M10,18h10",
        "ic_video_quality" to "M4,4h16v16H4zM8,8v8M8,12h3M11,8v8M14,8h2l2,2v4l-2,2h-2z",
        "ic_video_ratio" to "M3,5h18v14H3zM6,10V8h3M15,16h3v-2",
    )

    /**
     * 播放页上复用的通用图标单线版本。仅通过 [SingleLineIconDrawable] 在播放页生效，
     * 不改写全局 drawable，避免影响其它页面。
     */
    val PLAYER_EXTRA_PATHS: Map<String, String> = mapOf(
        "ic_settings" to "M19.14,12.94a7.07,7.07 0 0 0,0 -1.88l2.03,-1.58a.5,.5 0 0 0,.12 -.64l-1.92,-3.32a.5,.5 0 0 0,-.61 -.22l-2.39,.96a7.03,7.03 0 0 0,-1.63 -.94l-.36,-2.54a.5,.5 0 0 0,-.5 -.42h-3.84a.5,.5 0 0 0,-.5 .42l-.36,2.54c-.59,.24 -1.13,.56 -1.63,.94l-2.39,-.96a.5,.5 0 0 0,-.61 .22L2.71,8.84a.5,.5 0 0 0,.12 .64l2.03,1.58a7.07,7.07 0 0 0,0 1.88l-2.03,1.58a.5,.5 0 0 0,-.12 .64l1.92,3.32a.5,.5 0 0 0,.61 .22l2.39,-.96c.5,.38 1.04,.7 1.63,.94l.36,2.54a.5,.5 0 0 0,.5 .42h3.84a.5,.5 0 0 0,.5 -.42l.36,-2.54c.59,-.24 1.13,-.56 1.63,-.94l2.39,.96a.5,.5 0 0 0,.61 -.22l1.92,-3.32a.5,.5 0 0 0,-.12 -.64l-2.03,-1.58z M12,15.5a3.5,3.5 0 1 1,0 -7a3.5,3.5 0 1 1,0 7",
        "ic_download" to "M19,9h-4V3H9v6H5l7,7 7,-7z M5,19h14",
        "ic_danmaku" to "M4,4h16a2,2 0 0 1,2 2v12a2,2 0 0 1,-2 2H4a2,2 0 0 1,-2 -2V6a2,2 0 0 1,2 -2z M4,9h10 M17,9h3 M4,13h4 M10,13h10 M4,17h7 M13,17h7",
        "ic_back" to "M20,12H5M11,5.5L4.5,12L11,18.5",
        "ic_brightness" to "M12,7a5,5 0 1 1,0 10a5,5 0 1 1,0 -10 M12,2v2 M12,20v2 M2,12h2 M20,12h2 M4.93,4.93l1.41,1.41 M17.66,17.66l1.41,1.41 M4.93,19.07l1.41,-1.41 M17.66,6.34l1.41,-1.41",
        "ic_bug_report_outline" to "M8,11H4 M20,11h-4 M6,6l2.5,2.5 M18,6l-2.5,2.5 M6,18l2.5,-2.5 M18,18l-2.5,-2.5 M8,20h8 M10,7V5h4v2 M12,7a4,4 0 0 0,-4 4v3a4,4 0 0 0,8 0v-3a4,4 0 0 0,-4 -4z",
        "ic_chapter_list" to "M4,6h16 M4,12h16 M4,18h16",
        "ic_close_with__shadow" to "M6,6L18,18 M18,6L6,18",
        "ic_fast_forward" to "M4,5.5L13,12L4,18.5Z M13,5.5L22,12L13,18.5Z",
        "ic_fast_rewind" to "M20,5.5L11,12L20,18.5Z M11,5.5L2,12L11,18.5Z",
        "ic_play_24dp" to "M8,5L19,12L8,19Z",
        "ic_skip_next" to "M6,5.5L15.5,12L6,18.5Z M18,5V19",
        "ic_skip_previous" to "M18,5.5L8.5,12L18,18.5Z M6,5V19",
        "ic_speed_control" to "M4,6L10.5,12L4,18 M11.5,6L18,12L11.5,18",
        "ic_timer_black_24dp" to "M9,2h6 M12,9v4l2.5,1.5 M12,21a8,8 0 1 1,0 -16a8,8 0 1 1,0 16",
        "ic_volume_up" to "M11,5L6.5,9H3V15H6.5L11,19V5Z M15,9a4.2,4.2 0 0 1,0 6 M17.5,6.5a7.7,7.7 0 0 1,0 11",
    )

    val PLAYER_ALL_IDS: Set<String> = PLAYER_IDS.toSet() + PLAYER_EXTRA_PATHS.keys

    fun extraPath(id: String): String? = PLAYER_EXTRA_PATHS[id]
}
