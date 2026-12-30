package com.november.mcphone.core.client;

import com.november.mcphone.MCphone;
import com.november.mcphone.api.client.app.IPhoneApp;
import com.november.mcphone.core.client.anim.AppTransition;
import com.november.mcphone.core.client.home.HomeArrangement;
import com.november.mcphone.core.client.home.HomeBackdrop;
import com.november.mcphone.core.client.home.HomeFolderView;
import com.november.mcphone.core.client.home.HomeInput.FolderDrag;
import com.november.mcphone.api.client.ui.PhoneViewport;
import com.november.mcphone.api.client.store.AppInfo;
import com.november.mcphone.api.client.ui.IPhonePage;
import com.november.mcphone.api.client.ui.PhoneCanvas;
import com.november.mcphone.core.PhoneItem;
import com.november.mcphone.core.PhoneItemData;
import com.november.mcphone.core.PhoneLocation;
import com.november.mcphone.platform.client.Draw;
import com.november.mcphone.feature.chat.client.ChatAddContact;
import com.november.mcphone.feature.chat.client.ChatConversation;
import com.november.mcphone.feature.chat.client.ChatAttachment;
import com.november.mcphone.core.ServerConfig;
import com.november.mcphone.feature.chat.client.ChatImageCache;
import com.november.mcphone.feature.chat.client.ChatImageSender;
import com.november.mcphone.feature.chat.client.FtbTeamsChat;
import com.november.mcphone.feature.chat.client.ChatList;
import com.november.mcphone.feature.chat.client.ChatContacts;
import com.november.mcphone.feature.chat.client.ChatProfile;
import com.november.mcphone.feature.chat.client.ChatGroupCreate;
import com.november.mcphone.feature.chat.client.ChatGroupDetails;
import com.november.mcphone.feature.chat.client.ChatMediaPicker;
import com.november.mcphone.feature.chat.client.StickerLibrary;
import com.november.mcphone.feature.gallery.client.Gallery;
import com.november.mcphone.feature.gallery.client.PhotoLibrary;
import com.november.mcphone.feature.music.client.MusicPage;
import com.november.mcphone.feature.notes.client.NoteEditor;
import com.november.mcphone.feature.notes.client.NotesList;
import com.november.mcphone.feature.reader.BookRef;
import com.november.mcphone.feature.reader.client.BookList;
import com.november.mcphone.feature.reader.client.TxtLibrary;
import com.november.mcphone.feature.reader.client.TxtReaderPage;
import com.november.mcphone.feature.reader.client.source.BookSources;
import com.november.mcphone.feature.settings.client.AboutPage;
import com.november.mcphone.feature.settings.client.changelog.Changelog;
import com.november.mcphone.feature.settings.client.changelog.ChangelogClient;
import com.november.mcphone.feature.settings.client.changelog.ChangelogPage;
import com.november.mcphone.feature.settings.client.AppManagerDetail;
import com.november.mcphone.feature.settings.client.AppManagerPage;
import com.november.mcphone.feature.settings.client.SettingsList;
import com.november.mcphone.feature.settings.client.DeviceNameEditor;
import com.november.mcphone.feature.settings.client.FontColorPicker;
import com.november.mcphone.feature.settings.client.HudPage;
import com.november.mcphone.feature.settings.client.PhoneHudEditor;
import com.november.mcphone.feature.settings.client.UiScalePage;
import com.november.mcphone.feature.settings.client.WallpaperPicker;
import com.november.mcphone.feature.settings.client.WallpaperStore;
import com.november.mcphone.feature.store.client.AppDetail;
import com.november.mcphone.feature.store.client.AppStore;
import com.november.mcphone.feature.store.client.CompanionApps;
import com.november.mcphone.feature.clock.client.ClockPage;
import com.november.mcphone.feature.weather.client.WeatherPage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.november.mcphone.platform.client.PhoneScreenBase;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 手机主屏幕 GUI：管理各页面之间的导航（{@link Mode}）、分发输入、兜住附属页面的异常 */
public final class PhoneScreen extends PhoneScreenBase {

    public enum Mode { MAIN, SETTINGS, WALLPAPER_PICKER, FONT_COLOR_PICKER, UI_SCALE, HUD, APP_MANAGER, APP_MANAGER_DETAIL, MUSIC_PLAYER, APP_STORE, APP_DETAIL, COMPANION_APPS, ADDON_PAGE, ABOUT, CHANGELOG, GALLERY, DEVICE_NAME, CHAT, CHAT_PROFILE, CHAT_PLAYER_PROFILE, CHAT_CONTACTS, CHAT_NEW_FRIENDS, CHAT_ADD_CONTACT, CHAT_CONVERSATION, CHAT_GROUP_CONVERSATION, CHAT_GROUP_CREATE, CHAT_GROUP_DETAILS, CHAT_PHOTO_PICKER, CHAT_STICKER_PICKER, NOTES, NOTE_EDIT, CLOCK, WEATHER, READER, TXT_BOOK, VAULT, AUTHOR_KEY }

    private final long openTimeMs;
    private boolean animationDone;

    private Mode mode = Mode.MAIN;
    private final WallpaperPicker wallpaperPicker = new WallpaperPicker();
    private final FontColorPicker fontColorPicker = new FontColorPicker();
    private final UiScalePage uiScalePage = new UiScalePage();
    private final HudPage hudPage = new HudPage();

    private final SettingsList settingsList = new SettingsList();
    private final List<SettingsList.Item> settingItems = new ArrayList<>();

    private final AppManagerPage appManagerPage = new AppManagerPage();

    /** 保险箱口令页（§17.4.4）。口令只在它里面、只在内存里 */
    private final com.november.mcphone.core.script.client.VaultPage vaultPage =
            new com.november.mcphone.core.script.client.VaultPage();

    /** 「设置 → 开发者 → 我的签名密钥」（§12.6）。只显示指纹，一个私钥字节都不显示 */
    private final com.november.mcphone.feature.settings.client.AuthorKeyPage authorKeyPage =
            new com.november.mcphone.feature.settings.client.AuthorKeyPage();

    private final AppManagerDetail appManagerDetail = new AppManagerDetail();

    /** 1.9.1 起有滚动状态，不再是纯静态的一页 */
    private final AboutPage aboutPage = new AboutPage();
    private final ChangelogPage changelogPage = new ChangelogPage();
    private final ChangelogPage changelogDialog = new ChangelogPage();
    private boolean changelogChecked, changelogPopup;
    private Path changelogRecord;

    /** 在 App 管理器里点中、正要进详情页的那一个 */
    private IPhoneApp pendingManagedApp;

    private final MusicPage musicPage = new MusicPage();

    private final AppStore appStore = new AppStore();
    private final AppDetail appDetail = new AppDetail();
    private final CompanionApps companionApps = new CompanionApps();

    /**
     * 附属 App 当前打开的那一页，null 表示没有。
     * 每个回调都要兜 Throwable 而不是 Exception：引用没装的模组类抛的是 NoClassDefFoundError。
     */
    private PhoneViewport cachedAddonViewport;
    private final PhonePageHost addonHost = new PhonePageHost((page, error) ->
            MCphone.LOGGER.error("[MCphone] 附属页面 {} 回调失败", page.getClass().getName(), error));

    private final Gallery gallery = new Gallery();

    private final DeviceNameEditor deviceNameEditor = new DeviceNameEditor();

    private final ChatList chatList = new ChatList();
    private final ChatProfile chatProfile=new ChatProfile();
    private Mode profileReturnMode=Mode.CHAT;
    private UUID profileTarget;
    private String profileFallback="";
    private void openPlayerProfile(UUID id) {
        openPlayerProfile(id,"");
    }
    private void openPlayerProfile(UUID id,String knownName) {
        profileTarget=id;profileFallback=knownName;profileReturnMode=mode;navigateTo(Mode.CHAT_PLAYER_PROFILE);
    }
    private final ChatContacts chatContacts = new ChatContacts();
    private final ChatGroupCreate chatGroupCreate = new ChatGroupCreate();
    private final ChatGroupDetails chatGroupDetails = new ChatGroupDetails();
    private final ChatAddContact chatNewFriends = ChatAddContact.newFriends();
    private Mode chatReturnMode = Mode.CHAT;
    private final ChatAddContact chatAddContact = new ChatAddContact();
    private final ChatConversation chatConversation = new ChatConversation();
    /**
     * 「挑一张发出去」的两页：一页盯着截图目录，一页盯着表情目录。
     * 同一个类的两个实例——除了目录与标题，它们做的是一模一样的事，见 {@link ChatMediaPicker}。
     */
    private final ChatMediaPicker chatPhotoPicker = new ChatMediaPicker(
            PhotoLibrary.folder(), "mcphone.chat.pick_photo", "mcphone.chat.pick_photo_empty", false);

    private final ChatMediaPicker chatStickerPicker = new ChatMediaPicker(
            StickerLibrary.folder(), "mcphone.chat.pick_sticker", "mcphone.chat.pick_sticker_empty", true);

    private final NotesList notesList = new NotesList();
    private final NoteEditor noteEditor = new NoteEditor();

    private final BookList bookList = new BookList();

    /**
     * 正在读的那本本地 txt。
     *
     * 与别的书不同：模组的手册点开之后是那个模组自己的界面，这一部手机就退下去了；
     * 本地小说没有别人可以还给，翻书的界面是我们自己的一页，见 {@link TxtReaderPage}
     */
    private final TxtReaderPage txtReader = new TxtReaderPage();

    /** 待打开的会话对端：navigateTo 不带参数，进会话前先存这里 */
    private UUID pendingConversationPeer;
    private boolean pendingConversationIsGroup;
    /** 当前/待打开的是 FTB Teams 队伍聊天：复用群聊页面与返回逻辑，但不是 MCphone 群。 */
    private boolean pendingConversationFtbTeam;
    private boolean inConversation() { return mode == Mode.CHAT_CONVERSATION || mode == Mode.CHAT_GROUP_CONVERSATION; }
    private Mode conversationMode() { return pendingConversationIsGroup ? Mode.CHAT_GROUP_CONVERSATION : Mode.CHAT_CONVERSATION; }

    /**
     * 手机在玩家身上的位置，设备名要写回这一部。
     *
     * 不是 final：挂在 HUD 上那部能活很久，而这期间玩家完全可能把手机在背包里挪个格、
     * 从饰品栏取到手上。位置跟着走，见 {@link #relocate}。
     */
    private PhoneLocation location;

    private final HomeGrid homeGrid = new HomeGrid();
    private final HomeFolderView homeFolder = new HomeFolderView();
    private final HomeBackdrop folderBackdrop = new HomeBackdrop();
    private AppTransitionRenderer appMotion;

    private int phoneLeft, phoneTop;

    /**
     * 这一台是手机还是平板 —— 屏幕多大全看它，见 {@link DeviceMetrics}。
     *
     * <b>开机那一刻定下来，之后只在 {@link #relocate} 时重算</b>，不是每帧去问物品堆。
     * 每帧问也不贵（就是取一格物品），但那意味着尺寸可以在任意一帧变：玩家在背包里
     * 把平板换成手机，界面会在半路上换一套布局，而各页的滚动位置、拖动状态都是按
     * 旧尺寸记的。位置换了才重算，是唯一一处"手上这台确实换了"的地方。
     */
    private DeviceMetrics metrics;

    private boolean layoutDirty = true;
    private long nowMs;

    /** 续开只做一次：init 还会因为改窗口大小再来一遍，那时不该把玩家挪回去 */
    private boolean sessionResumed;

    /**
     * 这一部是不是 HUD 上那部手机。两个字段管的是两件不同的事，别合并：
     *
     * <ul>
     *   <li><b>hudOwned</b> —— 谁负责关它。true 表示它的生死归 {@link PhoneHud}：
     *       Minecraft 走 removed() 时【不能】真的拆，因为松开 Alt、或者从书架点开一本书
     *       把它顶掉，都只是它不再是 mc.screen，人还在副手上拿着，屏幕也还亮着。</li>
     *   <li><b>hudMode</b> —— 这一帧画在哪儿。true 画在 HUD 那个角上、用 HUD 的倍数、
     *       不铺背景；false 照旧居中、用 {@link PhoneScale} 的倍数、铺满背景。</li>
     * </ul>
     *
     * 同一部手机按住 Alt 时 hudMode 为 true（在原地放大操作），按开机键全屏打开时由
     * PhoneHud 翻成 false（挪到屏幕正中），而 hudOwned 仍为 true；方块键则明确退出
     * HUD 托管，把关闭责任交回普通全屏界面。
     */
    private boolean hudOwned;

    private boolean hudMode;

    /** HUD 上正抓着手机挪位置。按在边框或状态栏上开始，见 {@link #isOnHudHandle} */
    private boolean hudDragging;

    /** 按下那一刻，光标相对机身左上角的偏移。不记的话手机会"跳"到光标下面 */
    private int hudGrabX, hudGrabY;

    /**
     * HUD 那一帧用的"鼠标位置"：一个远在屏幕外的点。
     *
     * 手机只是挂着的时候收不到任何输入，但各页的 render 都要一对鼠标坐标去画悬停高亮。
     * 不给的话它们会沿用上一次传进来的值——手机安安静静挂在角落里，里面却有一行一直亮着。
     */
    private static final int NO_MOUSE = -10_000;

    /** 全屏读书时四周留多少。留一圈是为了不贴着窗口边，不是为了好看 */
    private static final int READING_MARGIN = 10;

    public PhoneScreen(PhoneLocation location) {
        super(Component.translatable("mcphone.gui.home"));
        this.location = location;
        this.metrics = metricsAt(location);
        this.openTimeMs = System.currentTimeMillis();
        this.nowMs = this.openTimeMs; // 初次渲染前的布局也必须使用有效动画时间
        this.animationDone = PhoneTheme.OPEN_ANIMATION_MS <= 0;
    }

    /**
     * 这个位置上放着的是哪种设备，按它取屏幕尺寸。
     *
     * 玩家不在（刚断线、还没进世界）或那儿已经空了，就按手机那套画 —— 这一帧多半正要
     * 关掉，但在关掉之前总得有一套尺寸能用，见 {@link DeviceMetrics#of}。
     */
    private static DeviceMetrics metricsAt(PhoneLocation location) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return DeviceMetrics.PHONE;
        return DeviceMetrics.of(PhoneItem.kindOf(location.resolve(player)));
    }

    /** 这一台的屏幕尺寸。{@link PhoneHud} 摆位置时要按它算机身多大 */
    public DeviceMetrics metrics() {
        return metrics;
    }

    public void navigateTo(Mode target) {
        if (this.mode == target) return;
        // FTB 队伍会话的开关已关、退出队伍或换了队伍时，不恢复旧会话，回聊天列表。
        if (target == Mode.CHAT_GROUP_CONVERSATION
                && (pendingConversationFtbTeam || FtbTeamsChat.matchesTeam(pendingConversationPeer))
                && !FtbTeamsChat.isCurrentTeam(pendingConversationPeer)) {
            pendingConversationFtbTeam = false;
            target = Mode.CHAT;
        }
        // onClose 可以打开另一页。先交还旧动画的控制权，避免下一帧再次关闭新页面。
        if (target == Mode.MAIN) appMotion = null;
        else if (appMotion != null) appMotion.finishOpen();
        if (mode == Mode.MAIN) {
            homeFolder.close();
            homeGrid.cancelInput();
        }
        // 临时聊天子页记住来源；附件页返回会话时保留原来源。
        if ((target == Mode.CHAT_ADD_CONTACT || target == Mode.CHAT_CONVERSATION || target == Mode.CHAT_GROUP_CONVERSATION || target == Mode.CHAT_GROUP_CREATE)
                && (mode == Mode.CHAT || mode == Mode.CHAT_CONTACTS || mode == Mode.MAIN)) {
            chatReturnMode = mode == Mode.CHAT_CONTACTS ? Mode.CHAT_CONTACTS : Mode.CHAT;
        }

        // 进详情页不算离开商店：reset 会清掉页码
        if (this.mode == Mode.APP_STORE
                && target != Mode.APP_STORE && target != Mode.APP_DETAIL
                && target != Mode.COMPANION_APPS) {
            appStore.reset();
        }

        // ESC 关机、被顶掉、断线不经过 navigateTo，那几条由 removed() 兜住
        if (this.mode == Mode.ADDON_PAGE && target != Mode.ADDON_PAGE) {
            Mode leaving = this.mode;
            closeAddonPage();
            // 清理回调可发起另一次导航；不能再用旧目标覆盖新页面。
            if (addonHost.page() != null || this.mode != leaving) return;
        }

        if (this.mode == Mode.COMPANION_APPS) companionApps.reset();
        if (target == Mode.COMPANION_APPS) companionApps.refresh();

        if (this.mode == Mode.GALLERY) gallery.close();
        if (target == Mode.GALLERY) gallery.open();

        if (this.mode == Mode.DEVICE_NAME) deviceNameEditor.close();
        if (target == Mode.DEVICE_NAME) deviceNameEditor.open(location);

        // 离开保险箱页就把口令抹掉 —— 那是它在内存里存在的全部时间
        if (this.mode == Mode.VAULT) vaultPage.close();
        if (target == Mode.VAULT) vaultPage.open();

        if (this.mode == Mode.AUTHOR_KEY) authorKeyPage.close();
        if (target == Mode.AUTHOR_KEY) authorKeyPage.open();

        if (this.mode == Mode.CHAT) chatList.close();
        if (target == Mode.CHAT) chatList.open();

        if (this.mode == Mode.CHAT_PROFILE || this.mode == Mode.CHAT_PLAYER_PROFILE) chatProfile.close();
        if (target == Mode.CHAT_PROFILE) chatProfile.open();
        if (target == Mode.CHAT_PLAYER_PROFILE) chatProfile.openPlayer(profileTarget,profileFallback);
        if (this.mode == Mode.CHAT_CONTACTS) chatContacts.close();
        if (target == Mode.CHAT_CONTACTS) chatContacts.open();
        if (this.mode == Mode.CHAT_NEW_FRIENDS) chatNewFriends.close();
        if (target == Mode.CHAT_NEW_FRIENDS) chatNewFriends.open();

        if (this.mode == Mode.CHAT_ADD_CONTACT) chatAddContact.close();
        if (target == Mode.CHAT_ADD_CONTACT) chatAddContact.open();

        boolean keepConversation=false;
        if (mode == Mode.CHAT_CONVERSATION && target == Mode.CHAT_PLAYER_PROFILE)
            keepConversation=chatConversation.suspendForProfile(profileTarget);
        else if (mode == Mode.CHAT_PLAYER_PROFILE && profileReturnMode == Mode.CHAT_CONVERSATION
                && target == Mode.CHAT_CONVERSATION)
            keepConversation=chatConversation.resumeFromProfile(pendingConversationPeer);
        if (!keepConversation) {
            // 资料页也可能持有暂离的会话；真正离开时按资源归属清理，不只看当前页面。
            if (chatConversation.peer()!=null) chatConversation.close();
            if (target == Mode.CHAT_CONVERSATION) chatConversation.open(pendingConversationPeer);
            if (target == Mode.CHAT_GROUP_CONVERSATION) {
                if (pendingConversationFtbTeam || FtbTeamsChat.matchesTeam(pendingConversationPeer)) {
                    pendingConversationFtbTeam = true;
                    chatConversation.openFtbTeam();
                } else {
                    chatConversation.openGroup(pendingConversationPeer);
                }
            }
        }
        if (target == Mode.CHAT_CONVERSATION) pendingConversationFtbTeam = false;
        if (target == Mode.CHAT_CONVERSATION || target == Mode.CHAT_GROUP_CONVERSATION) pendingConversationIsGroup = target == Mode.CHAT_GROUP_CONVERSATION;
        if (mode == Mode.CHAT_GROUP_CREATE) chatGroupCreate.close();
        if (target == Mode.CHAT_GROUP_CREATE) chatGroupCreate.open();
        if (mode == Mode.CHAT_GROUP_DETAILS) chatGroupDetails.close();
        if (target == Mode.CHAT_GROUP_DETAILS) chatGroupDetails.open(pendingConversationPeer);

        if (this.mode == Mode.CHAT_PHOTO_PICKER) chatPhotoPicker.close();
        if (target == Mode.CHAT_PHOTO_PICKER) chatPhotoPicker.open();

        if (this.mode == Mode.CHAT_STICKER_PICKER) chatStickerPicker.close();
        if (target == Mode.CHAT_STICKER_PICKER) chatStickerPicker.open();

        if (target == Mode.WALLPAPER_PICKER) {
            WallpaperStore.refresh();
            wallpaperPicker.open();
        }

        if (this.mode == Mode.NOTES) notesList.close();
        if (target == Mode.NOTES) notesList.open();

        // 每次进书架都重扫一遍书源，理由见 BookList.open()
        if (this.mode == Mode.READER) bookList.close();
        if (target == Mode.READER) bookList.open(font, metrics.contentWidth());

        // 离开阅读页就把书放掉：那里面攥着整本书的文本，几 MB
        if (this.mode == Mode.TXT_BOOK && target != Mode.TXT_BOOK) txtReader.close();
        if (target == Mode.APP_MANAGER) appManagerPage.open();

        if (this.mode == Mode.APP_MANAGER_DETAIL) appManagerDetail.close();
        if (target == Mode.APP_MANAGER_DETAIL) appManagerDetail.open(pendingManagedApp);

        // 离开音乐页不停音乐，close 只收界面
        if (this.mode == Mode.MUSIC_PLAYER) musicPage.close();
        if (target == Mode.MUSIC_PLAYER) musicPage.open();

        if (this.mode == Mode.NOTE_EDIT) noteEditor.close();

        if (this.mode == Mode.FONT_COLOR_PICKER) fontColorPicker.close();
        // 拖着条离开这一页的话，拖动状态要收掉，否则下次进来还当自己在拖
        if (this.mode == Mode.UI_SCALE) uiScalePage.close();

        if (target == Mode.ABOUT) aboutPage.open();
        if (target == Mode.CHANGELOG) changelogPage.open(ChangelogClient.releases());

        // 时钟的"时间停没停"是跨帧累计的判断，离开时清掉
        if (this.mode == Mode.CLOCK) ClockPage.reset();

        if (target == Mode.UI_SCALE) uiScalePage.open();

        // 与界面大小那一页同理：拖着条被导航栏带走时，那一次拖动也要落盘
        if (this.mode == Mode.HUD) hudPage.close();
        if (target == Mode.HUD) hudPage.open();

        this.mode = target;
        settingsList.open();
    }

    public void back() {
        navigateTo(Mode.MAIN);
    }

    /**
     * 把图片文件拖进游戏窗口 —— 正开着某个会话时，等同于选了这张图发出去。
     *
     * 为什么值得有这一条：从相册选图的前提是那张图【已经在截图目录里】。而玩家想发的
     * 常常是刚从别处存下来的一张图，按现在的路子他得先把文件手动挪进 screenshots/，
     * 再开手机进相册翻出来。拖进来一步到位。
     *
     * 原版把窗口的拖放回调转给当前 Screen（MouseHandler.onDrop），所以这里只要覆写就行，
     * 不必自己碰 GLFW。
     *
     * 一次只收第一张图：上传本来就是一次一张（见 ChatImageSender），拖一叠进来时挑第一张
     * 比整批拒绝有用。不是图片的文件说一句就算了——玩家多半是拖错了窗口。
     */
    @Override
    public void onFilesDrop(List<Path> files) {
        if (changelogPopup) return;
        // 表情页开着时，拖进来是"收进表情目录"而不是"发出去"：那一页的语境就是攒表情。
        // 这也是表情唯一的游戏内导入方式——弹系统文件选择器要 AWT，在 macOS 上与游戏抢主线程
        if (mode == Mode.CHAT_STICKER_PICKER) {
            importStickers(files);
            return;
        }

        // 书架/书城/正在看书时拖进来 txt ＝ 收进小说目录。与表情同一个道理：那一页的语境
        // 就是"我的书"，而这是除了自己去翻文件夹之外唯一的导入方式
        if (mode == Mode.READER || mode == Mode.TXT_BOOK) {
            importBooks(files);
            return;
        }

        if (mode == Mode.CHAT_GROUP_CONVERSATION && chatConversation.isFtbTeam()) {
            tellPlayer("mcphone.chat.ftbteam.no_images");
            return;
        }
        UUID target = switch (mode) {
            case CHAT_CONVERSATION, CHAT_GROUP_CONVERSATION -> chatConversation.peer();
            // 选照片那一页也收：人已经在"挑一张"的语境里了，拖进来是同一个意思
            case CHAT_PHOTO_PICKER -> pendingConversationPeer;
            default -> null;
        };
        if (target == null) return;

        if (!ServerConfig.clientAllowChatImages()) {
            tellPlayer("mcphone.chat.image_disabled");
            return;
        }
        Path picture = files.stream().filter(PhoneScreen::looksLikeImage).findFirst().orElse(null);
        if (picture == null) {
            tellPlayer("mcphone.chat.drop_not_image");
            return;
        }

        if (pendingConversationIsGroup) ChatImageSender.sendGroup(target, picture); else ChatImageSender.send(target, picture);
        if (mode == Mode.CHAT_PHOTO_PICKER) navigateTo(conversationMode());
    }

    /**
     * 把拖进来的 txt 收进小说目录。
     *
     * 与表情一样<b>收全部</b>：拖一整包小说进来是常事。收完刷新书城，玩家松手就能看见它们。
     * 不是 txt 的说一句就算了——玩家多半是拖错了窗口。
     */
    private void importBooks(List<Path> files) {
        int added = 0;
        String last = null;
        for (Path file : files) {
            String name = com.november.mcphone.feature.reader.client.TxtLibrary.importFrom(file);
            if (name != null) {
                added++;
                last = name;
            }
        }

        if (added == 0) {
            tellPlayer("mcphone.reader.txt.drop_not_txt");
            return;
        }

        // 书城那张表是缓存的，不刷新的话玩家要退出去再进来才看得见
        BookSources.refreshAll();
        bookList.open(font, metrics.contentWidth());

        tellPlayer("mcphone.reader.txt.imported",
                added == 1 ? last : String.valueOf(added));
    }

    /**
     * 把拖进来的图片收进表情目录。
     *
     * 这里【收全部】而不是只收第一张：拖一整包表情进来是常事，而导入不像发送那样一次只能一个。
     * 复制文件在后台线程做，完了回主线程重扫目录——玩家看到的是它们一张张出现在格子里。
     */
    private void importStickers(List<Path> files) {
        List<Path> pictures = files.stream().filter(PhoneScreen::looksLikeImage).toList();
        if (pictures.isEmpty()) {
            tellPlayer("mcphone.chat.drop_not_image");
            return;
        }

        net.minecraft.Util.backgroundExecutor().execute(() -> {
            int imported = 0;
            for (Path picture : pictures) {
                if (StickerLibrary.importFrom(picture) != null) imported++;
            }
            final int done = imported;
            Minecraft.getInstance().execute(() -> {
                StickerLibrary.refresh();
                if (done > 0) tellPlayer("mcphone.chat.sticker_imported", done);
                else tellPlayer("mcphone.chat.sticker_import_failed");
            });
        });
    }

    /**
     * 挑好的那张：发出去，然后立刻回会话——玩家要看的是那条消息冒出来，
     * 压缩与上传都在后面自己走。没挑（点了翻页、点了空白）就什么都不做。
     */
    private void sendPicked(Path picked) {
        if (picked == null) return;
        if (pendingConversationIsGroup) ChatImageSender.sendGroup(pendingConversationPeer, picked); else ChatImageSender.send(pendingConversationPeer, picked);
        navigateTo(conversationMode());
    }

    /**
     * 按扩展名判，不去读文件头。
     *
     * 真正能不能解码由 ImageIO 说了算（见 ImageCodec），这里只是别把一个拖错的
     * 存档或 jar 当成图片提交上去。这几种都是 ImageIO 自带解码器认得的。
     */
    private static boolean looksLikeImage(Path path) {
        String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                || name.endsWith(".gif") || name.endsWith(".bmp");
    }

    private void tellPlayer(String translationKey, Object... args) {
        // 动作栏而不是聊天框：玩家的眼睛正看着手机屏幕
        if (minecraft != null && minecraft.player != null) {
            com.november.mcphone.platform.PlayerAccess.message(minecraft.player, Component.translatable(translationKey, args), true);
        }
    }

    /** 正开着与这个人的会话吗，收到消息时据此决定要不要弹通知 */
    public boolean isViewingConversation(UUID peer) {
        return mode == Mode.CHAT_CONVERSATION && chatConversation.isViewing(peer);
    }
    public boolean isViewingGroup(UUID group) { return mode == Mode.CHAT_GROUP_CONVERSATION && chatConversation.isViewing(group); }

    /**
     * 点开一个 App：先问 openPage()，没有就走 onPress() 由它自己跳出去。
     *
     * 公开是为了快捷键：{@link AppHotkeyHandler} 先开机再调这一句，走的必须是
     * 与点图标【同一条】路——附属那一页的 onOpen/onClose 配对、异常兜底、
     * 主屏与 ADDON_PAGE 之间的模式切换都在这里面，另写一条迟早两边不一样。
     */
    public void launchApp(IPhoneApp app) {
        IPhonePage page;
        try {
            page = app.openPage();
        } catch (Throwable t) {
            MCphone.LOGGER.error("[MCphone] App {} 的 openPage() 抛异常，改用 onPress()",
                    app.getId(), t);
            page = null;
        }

        if (page != null) {
            openAddonPage(page);
            return;
        }

        try {
            app.onPress();
        } catch (Throwable t) {
            MCphone.LOGGER.error("[MCphone] App {} 的 onPress() 抛异常", app.getId(), t);
        }
    }

    private void launchFromIcon(IPhoneApp app, AppTransition.Icon icon, HomeFolderView.Origin source) {
        if (source != null) homeFolder.close();
        launchApp(app);
        // 只为实际进入本机的页面做动画。打开相机、容器、原生 Screen 和失败回退都不等待。
        if (mode == Mode.MAIN || icon == null || minecraft == null || minecraft.screen != this) return;
        if (source == null) folderBackdrop.captureDesktop(homeGrid.cellBounds(icon));
        String desktopId = source == null ? app.getId().toString() : source.id();
        appMotion = new AppTransitionRenderer(app, desktopId, metrics, icon, source);
    }

    private boolean movingApp() {
        return appMotion != null && appMotion.moving();
    }

    private boolean transitioning() {
        return homeFolder.moving() || movingApp();
    }

    private boolean closingApp() {
        return appMotion != null && appMotion.closing();
    }

    private void returnHome() {
        if (appMotion == null || !appMotion.close(homeGrid, AppTransitionRenderer.now())) {
            navigateTo(Mode.MAIN);
        } else if (mode == Mode.ADDON_PAGE) {
            // 收回期间鼠标松手不交给页面。即使中途反向，也不能留下旧的按键或拖动。
            addonHost.interactive(false);
            leaveFailedAddon();
        }
    }

    // 归位前保留活动页，因而反向时不需要二次触发 onPress / onOpen。
    private void finishMotion(long time) {
        homeFolder.finishMotion(time);
        if (appMotion == null || !appMotion.done(time)) return;
        if (appMotion.closing()) {
            var source = appMotion.source();
            navigateTo(Mode.MAIN);
            // 只有从文件夹启动未完成时的反向操作，才恢复到原来的文件夹页。
            if (source != null && mode == Mode.MAIN && (hudOwned || minecraft != null && minecraft.screen == this)) {
                homeFolder.restore(source);
            }
        } else appMotion.finishOpen();
    }

    private PhoneViewport addonViewport() {
        computeLayout();
        int contentY = phoneTop + PhoneTheme.STATUS_BAR_HEIGHT;
        int contentW = metrics.contentWidth(), contentH = metrics.contentHeight();
        double scale = renderScale();
        PhoneViewport previous = cachedAddonViewport;
        if (previous == null || previous.x() != phoneLeft || previous.y() != contentY
                || previous.width() != contentW || previous.height() != contentH || previous.scale() != scale) {
            cachedAddonViewport = new PhoneViewport(phoneLeft, contentY, contentW, contentH, scale);
        }
        return cachedAddonViewport;
    }

    private boolean addonInteractive() {
        return !changelogPopup && !closingApp() && minecraft != null
                && minecraft.screen == this && minecraft.isWindowActive();
    }

    private void openAddonPage(IPhonePage page) {
        if (mode == Mode.ADDON_PAGE) appMotion = null;
        addonHost.open(page, addonViewport(), addonInteractive());
        navigateTo(addonHost.page() != null ? Mode.ADDON_PAGE : Mode.MAIN);
    }

    private void closeAddonPage() { addonHost.close(); }

    private void updateAddonContext() {
        if (addonHost.page() == null) return;
        addonHost.interactive(addonInteractive());
        addonHost.layout(addonViewport());
        leaveFailedAddon();
    }

    private void leaveFailedAddon() {
        if (mode == Mode.ADDON_PAGE && addonHost.page() == null) navigateTo(Mode.MAIN);
    }

    private boolean callPage(java.util.function.Predicate<IPhonePage> call) {
        boolean result = addonHost.invoke(call);
        leaveFailedAddon();
        return result;
    }

    private boolean pageCapturesKeyboard() { return callPage(IPhonePage::capturesKeyboard); }

    private void renderAddonPage(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        updateAddonContext();
        IPhonePage page = addonHost.page();
        if (page == null) { leaveFailedAddon(); return; }
        var viewport = addonViewport();
        PhoneCanvas canvas = new PhoneCanvas(g, font,
                viewport.x(), viewport.y(), viewport.width(), viewport.height(),
                mouseX, mouseY, partialTick, ThemeStyle.INSTANCE);
        try (var scope = new PhonePoseScope(g.pose())) {
            canvas.clipped(viewport.x(), viewport.y(), viewport.width(), viewport.height(),
                    () -> callPage(p -> { p.render(canvas); return true; }));
        }
    }

    /** Screen 由原版 tick；后台 HUD 由 PhoneHud tick，二者互斥。 */
    @Override public void tick() {
        finishMotion(AppTransitionRenderer.now());
        homeFolder.tick();
        super.tick();
        if (chatConversation.profileSuspended()) chatConversation.tick();
        updateAddonContext();
        if (addonHost.page() != null) callPage(p -> { p.tick(); return true; });
    }

    /** 已经因为裁剪没收干净警告过的页面，一个类只说一次，不刷屏 */
    private static final java.util.Set<String> SCISSOR_WARNED = new java.util.HashSet<>();

    /**
     * 附属页面画完之后，把它漏下来的裁剪框收掉。
     *
     * <h2>为什么值得专门兜这一下</h2>
     *
     * 裁剪是<b>全局状态</b>。附属 enableScissor 之后没走到 disableScissor（最常见的原因就是
     * 中间抛了异常），这一帧<b>剩下的所有东西</b>都会被切在它那个框里 —— 状态栏、导航栏、
     * 之后弹的通知，全没了；而且 GL 那边的 scissor 是跨帧留着的，下一帧照旧，直到有人
     * 再设一次。玩家看到的是「整个游戏界面缺了一块」，谁也想不到是某个手机 App 干的。
     *
     * <h2>怎么判断「没收干净」</h2>
     *
     * 交给 {@link Draw#scissorLeaked} —— 两支问的东西不一样（一支问 GuiGraphics 的裁剪栈，
     * 一支直接问 GL），各自的准确度与理由写在那个方法上。
     *
     * 这是<b>兜底</b>不是<b>保证</b>，正确写法仍然是让附属用
     * {@link com.november.mcphone.api.client.ui.PhoneCanvas#clipped}，那条路自带
     * try/finally，压根漏不了。
     *
     * 弹之前先判一次，而且栈弹空之后那个谓词也会变假（两支各自为什么见 Draw），
     * 所以永远不会把空栈弹穿。8 层是个够用的上限：正常没人嵌这么深，真嵌到了
     * 也说明那一页已经不对劲了。
     */
    private static void healLeakedScissor(GuiGraphics g, IPhonePage page) {
        if (!Draw.scissorLeaked(g)) return;

        for (int i = 0; i < 8 && Draw.scissorLeaked(g); i++) {
            g.disableScissor();
        }

        String name = page.getClass().getName();
        if (SCISSOR_WARNED.add(name)) {
            MCphone.LOGGER.warn("[MCphone] 附属页面 {} 开了裁剪没关，已替它收掉。"
                    + "不收的话这一帧之后的东西都会被切在它那个框里，还会跨帧留着。"
                    + "请改用 PhoneCanvas.clipped(x, y, w, h, () -> ...)，它自带 try/finally", name);
        }
    }

    /**
     * 打开一本本地 txt —— 由 {@code TxtBookSource.open} 调，那是点开书架上一本本地小说的落点。
     *
     * 公开是因为书源在另一个包里，而这件事只有手机自己做得了：翻书的是手机里的一页，
     * 不是另开的 Screen（与时钟、记事本一致，退出去还是手机）。
     */
    public void openTxtBook(TxtLibrary.Entry entry) {
        txtReader.open(entry);
        navigateTo(Mode.TXT_BOOK);
    }

    /**
     * 翻一页 —— 给 {@code ReaderKeyHandler} 用，那是"挂在 HUD 上边走边看"的唯一入口。
     *
     * 这一部手机没在看书就什么都不做（返回 false），由调用方决定要不要做别的。
     *
     * @param direction 正数往后翻，负数往前翻
     * @return 真的翻了才 true
     */
    public boolean turnReadingPage(int direction) {
        if (mode != Mode.TXT_BOOK) return false;
        return txtReader.turnPage(direction, font);
    }

    /** 导航栏 ◁ 走这里；ESC 不退层而是直接关机，见 {@link #keyPressed}。真的退了一层才 true */
    private boolean goBackOneLevel() {
        if (inHomeFolder()) { homeFolder.back(AppTransitionRenderer.now()); return true; }
        if (mode == Mode.CHANGELOG) { navigateTo(Mode.SETTINGS); return true; }
        if (mode == Mode.GALLERY && gallery.backToGrid()) return true;

        if (mode == Mode.DEVICE_NAME) {
            navigateTo(Mode.SETTINGS);
            return true;
        }

        if (mode == Mode.VAULT) {
            navigateTo(Mode.SETTINGS);
            return true;
        }

        if (mode == Mode.AUTHOR_KEY) {
            navigateTo(Mode.SETTINGS);
            return true;
        }

        // 首页菜单先收起，第二次返回再离开聊天页。
        if (mode == Mode.CHAT && chatList.dismissContextMenu()) return true;
        if (mode == Mode.CHAT_PROFILE || mode == Mode.CHAT_PLAYER_PROFILE) {
            if (!chatProfile.back()) navigateTo(mode == Mode.CHAT_PLAYER_PROFILE ? profileReturnMode : Mode.CHAT);
            return true;
        }
        if (mode == Mode.CHAT_CONTACTS) {
            if (!chatContacts.back()) navigateTo(Mode.CHAT);
            return true;
        }
        if (mode == Mode.CHAT_NEW_FRIENDS) {
            navigateTo(Mode.CHAT_CONTACTS); return true;
        }
        if (mode == Mode.CHAT_GROUP_CREATE) { navigateTo(chatReturnMode); return true; }
        if (mode == Mode.CHAT_GROUP_DETAILS) {
            if (!chatGroupDetails.back()) navigateTo(Mode.CHAT_GROUP_CONVERSATION);
            return true;
        }
        // 放大看的那张图先关掉：那不是一页，但它盖住了整块内容区，返回键该先收它
        if (inConversation() && chatConversation.dismissViewer()) return true;

        // 选照片、选表情都是从某个会话点进来的，返回自然回那个会话
        if (mode == Mode.CHAT_PHOTO_PICKER || mode == Mode.CHAT_STICKER_PICKER) {
            navigateTo(conversationMode());
            return true;
        }

        if (mode == Mode.CHAT_ADD_CONTACT || inConversation()) {
            navigateTo(chatReturnMode);
            return true;
        }

        if (mode == Mode.NOTE_EDIT) {
            navigateTo(Mode.NOTES);
            return true;
        }

        // 目录盖在正文上，返回键先收它；正文里再按才回书架
        if (mode == Mode.TXT_BOOK) {
            if (txtReader.back()) return true;
            navigateTo(Mode.READER);
            return true;
        }

        if (mode == Mode.ADDON_PAGE) {
            if (callPage(IPhonePage::onBack)) return true;
            returnHome();
            return true;
        }

        if (mode == Mode.APP_DETAIL || mode == Mode.COMPANION_APPS) {
            navigateTo(Mode.APP_STORE);
            return true;
        }

        if (mode == Mode.APP_MANAGER_DETAIL) {
            navigateTo(Mode.APP_MANAGER);
            return true;
        }

        // 设置的子页一律退回设置，而不是弹回主屏。
        // 原来只有「设备命名」与「关于」是这么走的，壁纸、字体颜色、App 管理器都直接
        // 回主屏——同一层的五项里三项走一条路、两项走另一条，玩家改完壁纸想接着改字色，
        // 得从主屏重新点进设置
        if (mode == Mode.ABOUT || mode == Mode.WALLPAPER_PICKER
                || mode == Mode.FONT_COLOR_PICKER || mode == Mode.UI_SCALE
                || mode == Mode.HUD || mode == Mode.APP_MANAGER) {
            navigateTo(Mode.SETTINGS);
            return true;
        }

        if (mode != Mode.MAIN) {
            returnHome();
            return true;
        }
        return false;
    }

    private void computeLayout() {
        // HUD 那副面孔每帧都重算：编辑器拖动时位置在变、倍数也可能刚被改过，而那条路上
        // 没有谁来置脏标记。几个整数运算而已，比再维护一处失效通知便宜
        if (hudMode) {
            layoutHud();
            return;
        }

        if (!layoutDirty) return;

        final int phoneW = metrics.totalWidth();
        final int phoneH = metrics.totalHeight();

        this.phoneLeft = (this.width - phoneW) / 2 + PhoneTheme.PHONE_BORDER;
        this.phoneTop = (this.height - phoneH) / 2 + PhoneTheme.PHONE_BORDER + PhoneTheme.SCREEN_Y_OFFSET;

        this.layoutDirty = false;
    }

    /**
     * HUD 那副面孔的位置。
     *
     * {@link PhoneHudPlacement} 给的是【机身左上角在窗口里的落点】，而这里要填的
     * phoneLeft/phoneTop 是【屏幕内区域左上角的未缩放坐标】——中间隔着 render() 里那层
     * "绕机身中心缩放"的变换，得把它解回去。
     *
     * 那层变换把点 p 映到 {@code c + (p - c) * s}（c 是机身中心，s 是倍数）。令机身左边缘
     * {@code phoneLeft - 边框} 映到 originX，解出来就是下面这一句。
     *
     * 用的是【不含开机动画】的倍数。含进去的话，动画那 150 毫秒里手机会一边变大一边往
     * 目标位置挪；而想要的效果是在原地弹出来。动画那一档留在 {@link #renderScale()} 里，
     * 它绕的是同一个中心，于是手机从中心长大，框的位置不动。
     */
    private void layoutHud() {
        final float s = PhoneHudPlacement.effectiveScale(metrics, this.width, this.height);
        final int b = PhoneTheme.PHONE_BORDER;
        final float halfW = metrics.screenW() / 2.0F;
        final float halfH = metrics.screenH() / 2.0F;

        int originX = PhoneHudPlacement.originX(metrics, this.width, this.height);
        int originY = PhoneHudPlacement.originY(metrics, this.width, this.height);

        this.phoneLeft = Math.round(originX - halfW + (b + halfW) * s);
        this.phoneTop = Math.round(originY - halfH + (b + halfH) * s) + PhoneTheme.SCREEN_Y_OFFSET;
    }

    private void invalidateLayout() { layoutDirty = true; }

    @Override
    protected void init() {
        super.init();
        invalidateLayout();

        if (!sessionResumed) {
            sessionResumed = true;
            resumeSession();
        }
        checkChangelog();
    }

    /** 续开上次关机时停的那一页，白名单与有效性由 {@link PhoneSession} 把关 */
    private void resumeSession() {
        Mode target = PhoneSession.resumeMode(location);
        if (target == null || target == Mode.MAIN) return;

        pendingConversationPeer = PhoneSession.resumePeer(location);
        pendingConversationFtbTeam = PhoneSession.resumeFtbTeam(location);
        navigateTo(target);
    }

    @Override
    public void resize(Minecraft mc, int w, int h) { super.resize(mc, w, h); invalidateLayout(); }

    /** HUD 唤出鼠标也只是操作游戏内浮窗，不显示整屏菜单背景。 */
    @Override
    protected boolean shouldDrawBackground() { return !hudMode; }

    @Override
    public void render(GuiGraphics g, int rawMouseX, int rawMouseY, float partialTick) {
        this.nowMs = System.currentTimeMillis();
        computeLayout();
        checkChangelog();

        // HUD 那副面孔不铺背景。铺了就把世界糊成一片，而它存在的全部意义正是"边玩边看"
        if (shouldDrawBackground()) Draw.screenBackground(this, g, rawMouseX, rawMouseY, partialTick);

        // 全屏读书：这一帧整块窗口都给那本书，机身、壁纸、状态栏、导航栏一概不画
        if (fullscreenReading()) {
            txtReader.render(g, READING_MARGIN, READING_MARGIN,
                    this.width - READING_MARGIN * 2, this.height - READING_MARGIN * 2,
                    0, 0, rawMouseX, rawMouseY, font);
            return;
        }

        drawPhone(g, rawMouseX, rawMouseY, partialTick);
    }

    /**
     * 这一帧是不是"整块窗口都给这本书"。
     *
     * HUD 上那副面孔永远不是：它挂在角上就该是小的，那正是它存在的理由。所以这里带上
     * {@code !hudMode}——同一个 PhoneScreen 实例既可能是全屏那副，也可能是 HUD 那副。
     */
    private boolean fullscreenReading() {
        return !changelogPopup && mode == Mode.TXT_BOOK && !hudMode && txtReader.isFullscreen();
    }

    /**
     * HUD 上的那一帧。由 {@link PhoneHud} 调 —— 此刻这部手机不是 mc.screen，收不到任何输入。
     *
     * 与 {@link #render} 走的是同一条绘制路径，只差两件事：不铺背景（世界要看得见），
     * 鼠标给的是 {@link #NO_MOUSE}（没有鼠标，也就不该有悬停）。
     */
    public void renderAsHud(GuiGraphics g, float partialTick) {
        this.nowMs = System.currentTimeMillis();
        computeLayout();
        drawPhone(g, NO_MOUSE, NO_MOUSE, partialTick);
    }

    private void checkChangelog() {
        // 在接收输入前决定是否显示，避免动画期间已按下的拖动被弹窗截断。
        // 被动 HUD 的 init/render 不算玩家打开手机。
        if (!changelogChecked && Minecraft.getInstance().screen == this) {
            changelogChecked = true;
            changelogRecord = ChangelogClient.pendingRecord();
            if (changelogRecord != null) {
                changelogDialog.open(List.of(Changelog.current(ChangelogClient.releases(), MCphone.getVersion())));
                changelogPopup = true;
            }
        }
    }

    /** 手机界面与被动 HUD 共用绘制路径；被动 HUD 不触发新版本提醒。 */
    private void drawPhone(GuiGraphics g, int rawMouseX, int rawMouseY, float partialTick) {
        // 从这里往下，所有页面拿到的都是换算过的坐标——它们按 120×200 算命中，
        // 而屏幕上画出来的是放大过的。{@link #render} 里那句铺背景的用的是原始坐标：
        // 它铺的是整个窗口，不在手机这层缩放里
        long motionTime = AppTransitionRenderer.now();
        finishMotion(motionTime);
        final double pointerX = unscaledX(rawMouseX);
        final double pointerY = unscaledY(rawMouseY);
        final int mouseX = changelogPopup ? NO_MOUSE : (int) Math.round(pointerX);
        final int mouseY = changelogPopup ? NO_MOUSE : (int) Math.round(pointerY);

        int sh = metrics.screenH();

        // 缩放的支点是【整块屏幕】的正中，与鼠标那两个反变换（unscaledX/Y）必须同一个点，
        // 包含平板右侧导航栏。
        float scale = renderScale();
        int cx = phoneLeft + metrics.screenW() / 2;
        int cy = phoneTop + metrics.screenH() / 2;

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1.0f);
        g.pose().translate(-cx, -cy, 0);

        boolean folderOpen = inHomeFolder();
        var folderFrame = folderOpen ? homeFolder.frame(motionTime) : null;
        PhoneChassis.drawScreenBackground(g, phoneLeft, phoneTop, metrics.screenW(), sh);
        if (folderOpen) {
            homeGrid.renderBehindFolder(g, phoneLeft, phoneTop, metrics, font, partialTick, folderBackdrop,
                    homeFolder.folderId(), homeFolder.anchor(), folderFrame == null ? 1 : folderFrame.depth());
        } else if (appMotion == null) {
            folderBackdrop.clearDesktop();
        }

        if (mode == Mode.MAIN) {
            PhoneChassis.drawStatusBar(g, font, phoneLeft, phoneTop, metrics, !folderOpen);
            if (folderOpen) {
                homeFolder.render(g, phoneLeft, phoneTop, metrics, font, mouseX, mouseY, partialTick,
                        folderBackdrop, folderFrame);
            } else {
                homeGrid.render(g, phoneLeft, phoneTop, metrics, font, nowMs, mouseX, mouseY, partialTick);
                if (!changelogPopup) {
                    var window = Minecraft.getInstance().getWindow();
                    folderBackdrop.rememberDesktop(phoneLeft, phoneTop, metrics, scale,
                            window.getGuiScaledWidth(), window.getGuiScaledHeight());
                }
            }
        } else {
            IPhonePage addon = mode == Mode.ADDON_PAGE ? addonHost.page() : null;
            try {
                if (movingApp()) {
                    if (mode == Mode.CHAT && !appMotion.closing()) chatList.prepareOpening(font, metrics.contentWidth());
                    appMotion.draw(g, phoneLeft, phoneTop, font, partialTick, homeGrid, folderBackdrop, motionTime,
                            () -> drawAppPage(g, NO_MOUSE, NO_MOUSE, partialTick));
                    PhoneChassis.drawStatusBar(g, font, phoneLeft, phoneTop, metrics);
                } else {
                    PhoneChassis.drawStatusBar(g, font, phoneLeft, phoneTop, metrics);
                    drawAppPage(g, mouseX, mouseY, partialTick);
                }
            } finally {
                // 宿主的窗口裁剪也要先出栈，否则会被当成附属泄漏。
                if (addon != null) healLeakedScissor(g, addon);
            }
        }

        PhoneChassis.drawNavBar(g, font, phoneLeft, phoneTop, metrics, mouseX, mouseY, !folderOpen);
        if (changelogPopup) {
            changelogDialog.render(g, phoneLeft, phoneTop, metrics.screenW(), sh, PhoneTheme.STATUS_BAR_HEIGHT, metrics.bottomNavHeight(),
                    font, true, pointerX, pointerY);
            if (changelogRecord != null) {
                ChangelogClient.shown(changelogRecord);
                changelogRecord = null;
            }
        }

        // 外壳最后画，盖在不透明的状态栏与导航栏之上；仍在 pushPose 内，开机动画要一起缩放。
        PhoneChassis.drawFrame(g, phoneLeft, phoneTop, metrics.screenW(), sh, metrics);

        g.pose().popPose();

    }

    private void drawAppPage(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 下面每一页都要这四个数。取成局部量是为了让分派那一长串看得见页面之间的差别
        // （谁多收一个 partialTick、谁要窗口尺寸），而不是被四个一模一样的常量名淹掉
        //
        // 【sw 是页面能用的宽，不是屏幕宽】：各页都按"左边 phoneLeft、宽 sw、上下扣掉
        // statusH 与 navH"算版面，把导航条占掉的地方从这两个数里扣掉，页面就自动让开了，
        // 一页的代码都不用改。平板上导航条立在右边，于是 sw 少 14、navH 变 0
        final int sw = metrics.contentWidth();
        final int sh = metrics.screenH();
        final int statusH = PhoneTheme.STATUS_BAR_HEIGHT;
        final int navH = metrics.bottomNavHeight();

        switch (mode) {
            case CHANGELOG -> changelogPage.render(g, phoneLeft, phoneTop, sw, sh, statusH, navH, font, false, mouseX, mouseY);
            case SETTINGS          -> {
                buildSettingItems();
                settingsList.render(g, phoneLeft, phoneTop,
                        sw, sh, statusH, navH,
                        mouseX, mouseY, font);
            }
            case WALLPAPER_PICKER  -> wallpaperPicker.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case FONT_COLOR_PICKER -> fontColorPicker.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case UI_SCALE          -> uiScalePage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font, metrics, this.width, this.height);
            case HUD               -> hudPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case APP_MANAGER       -> appManagerPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, partialTick, font);
            case APP_MANAGER_DETAIL -> appManagerDetail.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, partialTick, font);
            case MUSIC_PLAYER      -> musicPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case APP_STORE         -> appStore.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case APP_DETAIL        -> appDetail.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case ADDON_PAGE        -> renderAddonPage(g, mouseX, mouseY, partialTick);
            case COMPANION_APPS    -> companionApps.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case ABOUT             -> aboutPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH, font);
            case GALLERY           -> gallery.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case DEVICE_NAME       -> deviceNameEditor.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, partialTick, font);
            case VAULT             -> vaultPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case AUTHOR_KEY        -> authorKeyPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case CHAT              -> chatList.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case CHAT_GROUP_CREATE -> {
                chatGroupCreate.render(g, phoneLeft, phoneTop, sw, sh, statusH, navH, mouseX, mouseY, font, partialTick);
                UUID created = chatGroupCreate.consumeCreated();
                if (created != null) { pendingConversationFtbTeam = false; pendingConversationPeer = created; navigateTo(Mode.CHAT_GROUP_CONVERSATION); }
            }
            case CHAT_GROUP_DETAILS -> {
                chatGroupDetails.render(g, phoneLeft, phoneTop, sw, sh, statusH, navH, mouseX, mouseY, font);
                if (chatGroupDetails.consumeFinished()) navigateTo(chatReturnMode);
            }
            case CHAT_PROFILE, CHAT_PLAYER_PROFILE -> chatProfile.render(g,phoneLeft,phoneTop,sw,sh,statusH,navH,mouseX,mouseY,font,partialTick);
            case CHAT_CONTACTS     -> chatContacts.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH, mouseX, mouseY, font, partialTick);
            case CHAT_NEW_FRIENDS  -> chatNewFriends.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH, mouseX, mouseY, font);
            case CHAT_ADD_CONTACT  -> chatAddContact.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case CHAT_CONVERSATION, CHAT_GROUP_CONVERSATION -> {
                if (chatConversation.isFtbTeam() && !chatConversation.channelAvailable()) {
                    // 退出/更换队伍或关闭队伍聊天开关后，旧会话与草稿一起作废，回聊天列表。
                    navigateTo(Mode.CHAT);
                } else if (mode == Mode.CHAT_GROUP_CONVERSATION && com.november.mcphone.feature.chat.group.net.GroupClientCache.removed(pendingConversationPeer)) {
                    tellPlayer("mcphone.chat.group.removed"); navigateTo(chatReturnMode);
                } else chatConversation.render(g, phoneLeft, phoneTop, sw, sh, statusH, navH, mouseX, mouseY, partialTick, font);
            }
            case CHAT_PHOTO_PICKER -> chatPhotoPicker.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case CHAT_STICKER_PICKER -> chatStickerPicker.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case NOTES             -> notesList.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH, mouseX, mouseY, font);
            case CLOCK             -> ClockPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH, font);
            case WEATHER           -> WeatherPage.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH, font);
            case READER            -> bookList.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, partialTick, font);
            case TXT_BOOK          -> txtReader.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, font);
            case NOTE_EDIT         -> noteEditor.render(g, phoneLeft, phoneTop,
                    sw, sh, statusH, navH,
                    mouseX, mouseY, partialTick, font);
        }
    }

    private boolean inHomeFolder() {
        return mode == Mode.MAIN && homeFolder.isOpen();
    }

    /** 建一次就够。标签在这一刻定死；PhoneScreen 每次开机都是新造的，换语言重开就跟上 */
    private void buildSettingItems() {
        if (!settingItems.isEmpty()) return;

        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.gui.wallpaper").getString(),
                () -> navigateTo(Mode.WALLPAPER_PICKER)));
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.settings.font_color").getString(),
                () -> navigateTo(Mode.FONT_COLOR_PICKER),
                PhoneScreen::currentFontColorLabel));
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.settings.ui_scale").getString(),
                () -> navigateTo(Mode.UI_SCALE),
                () -> PhoneScale.percent() + "%"));
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.settings.hud").getString(),
                () -> navigateTo(Mode.HUD),
                () -> Component.translatable(PhoneHudPlacement.enabled()
                        ? "mcphone.gui.on" : "mcphone.gui.off").getString()));
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.settings.device_name").getString(),
                () -> navigateTo(Mode.DEVICE_NAME),
                this::currentDeviceNameLabel));
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.app.app_manager").getString(),
                () -> navigateTo(Mode.APP_MANAGER),
                () -> String.valueOf(PhoneScreenRegistry.getAppCount())));
        // 保险箱与我的签名密钥尚未开放，暂不注册设置入口；页面和已有数据继续保留。
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.changelog.title").getString(),
                () -> navigateTo(Mode.CHANGELOG)));
        settingItems.add(new SettingsList.Item(
                Component.translatable("mcphone.gui.about").getString(),
                () -> navigateTo(Mode.ABOUT)));

        settingsList.setItems(settingItems);
    }

    private String currentDeviceNameLabel() {
        if (minecraft == null || minecraft.player == null) return "";
        String name = PhoneItemData.getDeviceName(location.resolve(minecraft.player));
        return (name == null || name.isBlank())
                ? Component.translatable("mcphone.settings.device_name_unset").getString()
                : name;
    }

    private static String currentFontColorLabel() {
        return Component.translatable(FontPalette.current().translationKey()).getString();
    }

    /**
     * 这一帧整个手机要放大多少 —— 开场动画那一档乘玩家定的界面大小。
     *
     * 两者相乘而不是二选一：开机动画是"从 60% 弹到 100%"，界面大小是"100% 到底是多大"，
     * 各说各的一件事。乘起来之后动画照样是从小弹到大，只是终点变成了玩家定的那个尺寸。
     *
     * 鼠标坐标要按同一个数除回去，见 {@link #unscaledX}。
     */
    private float renderScale() {
        float base = hudMode
                ? PhoneHudPlacement.effectiveScale(metrics, this.width, this.height)
                : PhoneScale.effective(metrics, this.width, this.height);
        return getAnimationScale() * base;
    }

    private float getAnimationScale() {
        if (animationDone) return 1f;
        long elapsed = nowMs - openTimeMs;
        int dur = PhoneTheme.OPEN_ANIMATION_MS;
        if (elapsed >= dur) { animationDone = true; return 1f; }
        float t = (float) elapsed / dur;
        float c1 = 1.70158f, c3 = c1 + 1;
        return (float)(1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2)) * 0.4f + 0.6f;
    }

    /**
     * 撤掉缩放（开场动画的那一档 + 玩家定的界面大小）。结果仍是屏幕坐标，原点没挪到
     * 手机左上角，可以直接和 phoneLeft/phoneTop 比。
     *
     * 【所有】进到各页去的鼠标坐标都要先过这一道。各页是按 120×200 那个坐标系写的，
     * 界面放大之后画面变了、它们算命中的那套数没变，不换算的话点哪儿都不对。
     */
    private double unscaledX(double mx) {
        int cx = phoneLeft + metrics.screenW() / 2;
        return (mx - cx) / renderScale() + cx;
    }

    private double unscaledY(double my) {
        int cy = phoneTop + metrics.screenH() / 2;
        return (my - cy) / renderScale() + cy;
    }

    /** 点击是否落在手机机身（含边框）内。收的是【换算过】的坐标 */
    private boolean isInsidePhone(double lx, double ly) {
        int fl = phoneLeft - PhoneTheme.PHONE_BORDER;
        int ft = phoneTop - PhoneTheme.PHONE_BORDER;
        return lx >= fl && lx < fl + metrics.totalWidth()
            && ly >= ft && ly < ft + metrics.totalHeight();
    }

    /**
     * HUD 上挪手机的「把手」—— 边框那一圈，加顶上的状态栏。收的是【换算过】的坐标。
     *
     * 为什么不是整部手机可拖：机身里绝大部分是要点的（App 图标、列表、按钮、输入框），
     * 整个都能拖就没法用了。挑边框与状态栏是因为它们本来就没有任何可点的东西——这也正是
     * 一切浮动窗口的老规矩，抓标题栏挪窗口。
     *
     * 只算边框会太窄：8 像素的边框在默认 60% 下只剩 5 个屏幕像素，鼠标抓不住。带上
     * 10 像素高的状态栏之后，顶上那条把手有 18 个手机像素、约 11 个屏幕像素，够了。
     *
     * 改大小【不】走这里：它靠 Ctrl+滚轮，哪儿滚都算，理由见 {@link #mouseScrolled}。
     * 拖动没有这个待遇——按住左键拖本来就要落在某处，再叠一个修饰键只是白添一只手。
     */
    private boolean isOnHudHandle(double lx, double ly) {
        if (!hudMode || !isInsidePhone(lx, ly)) return false;

        boolean inScreen = lx >= phoneLeft && lx < phoneLeft + metrics.screenW()
                && ly >= phoneTop && ly < phoneTop + metrics.screenH();

        // 边框那一圈；或者屏幕里最上面那条状态栏
        return !inScreen || ly < phoneTop + PhoneTheme.STATUS_BAR_HEIGHT;
    }

    /**
     * 把手机挪到「机身左上角跟着光标走」的位置。
     *
     * 收的是【原始】屏幕坐标而不是换算过的：位置本来就是拿窗口坐标记的，而换算那一步
     * 依赖的 phoneLeft/phoneTop 正随着这次拖动在变——拿它去算等于一边量一边挪尺子。
     *
     * @param commit 松手了没有。拖的过程中只改不落盘，几十步拖动只对应一次写盘
     */
    private void dragHudTo(double rawX, double rawY, boolean commit) {
        PhoneHudPlacement.Placement p = PhoneHudPlacement.place(metrics,
                (int) Math.round(rawX) - hudGrabX,
                (int) Math.round(rawY) - hudGrabY,
                this.width, this.height);

        if (commit) {
            PhoneHudPlacement.setPlacement(p.anchor(), p.offsetX(), p.offsetY());
        } else {
            PhoneHudPlacement.preview(p.anchor(), p.offsetX(), p.offsetY());
        }
    }

    /**
     * 绑键界面正等着的话，收下这一下鼠标键；没在等就返回 false，什么都不做。
     *
     * 公开是给 {@link AppHotkeyHandler} 用的：它听的是 MouseHandler 一进门就发的
     * InputEvent.MouseButton.Pre，比 {@link #mouseClicked} 早得多，中间也不经过任何
     * 分发。绑键这件事走那条路最靠得住——理由见那边的注释。
     */
    public boolean captureHotkeyMouse(int button) {
        if (changelogPopup) return false;
        if (mode != Mode.APP_MANAGER_DETAIL || !appManagerDetail.isCapturingKey()) return false;
        appManagerDetail.captureMouse(button);
        return true;
    }

    @Override
    public boolean mouseClicked(double rawX, double rawY, int button) {
        if (changelogPopup) {
            if (changelogDialog.mouseClicked(unscaledX(rawX), unscaledY(rawY), button)) changelogPopup = false;
            return true;
        }
        long time = AppTransitionRenderer.now();
        finishMotion(time);
        if (transitioning()) {
            if (button != 0) return true;
            double x = unscaledX(rawX), y = unscaledY(rawY);
            if (!isInsidePhone(x, y)) {
                if (homeFolder.moving()) homeFolder.collapse(time);
                else onClose();
                return true;
            }
            switch (PhoneChassis.hitTestNavBar(x, y, phoneLeft, phoneTop, metrics)) {
                case BACK, HOME -> {
                    if (homeFolder.moving()) homeFolder.collapse(time);
                    else if (!appMotion.closing()) returnHome();
                }
                case TASKS -> { if (hudMode) PhoneHud.showFullscreen(this); else PhoneHud.showAsHud(this); }
                case NONE -> {
                    if (homeFolder.moving()) homeFolder.reverse(time);
                    else if (appMotion.closing()) appMotion.reopenAt(x - phoneLeft, y - phoneTop, time);
                    else returnHome();
                }
            }
            return true;
        }
        // 绑键界面等着的话这一下归它。正常情况下轮不到这里——AppHotkeyHandler 在
        // 更早的地方就收走并取消了事件；留着是兜底：万一哪个模组把那条事件截了，
        // 屏幕这条路还在。两条都试过之后仍然绑不上，那就说明这一下压根没进游戏
        if (captureHotkeyMouse(button)) return true;
        // 改名时同一次点击只交给输入框，点框外也不会顺带触发导航栏或收起手机。
        if (inHomeFolder() && (button != 0 || homeFolder.isRenaming())) {
            homeFolder.click(unscaledX(rawX), unscaledY(rawY), button, time);
            return true;
        }

        // 菜单打开时先接管所有点击，点机身外或导航栏也只关闭菜单，不穿透。
        if (mode == Mode.CHAT && dispatchChatHomeMenu(chatList, unscaledX(rawX), unscaledY(rawY), button, this::navigateTo))
            return true;
        if (inConversation() && (chatConversation.hasContextMenu()
                || button == 1 && isInsidePhone(unscaledX(rawX), unscaledY(rawY))))
            return chatConversation.mouseClicked(unscaledX(rawX), unscaledY(rawY), button);
        if (mode == Mode.ADDON_PAGE && button != 0) {
            updateAddonContext();
            double mx = unscaledX(rawX), my = unscaledY(rawY);
            if (addonViewport().contains(mx, my)) {
                addonHost.click(mx, my, button);
                leaveFailedAddon();
                return true;
            }
            return super.mouseClicked(rawX, rawY, button);
        }
        if (button != 0) return super.mouseClicked(rawX, rawY, button);

        // 全屏读书这一帧没有机身，也就没有"点机身外＝关机"这回事；坐标也不必换算
        // （那一层 pose 缩放没有加上去）。必须排在下面 isInsidePhone 那一句之前
        if (fullscreenReading()) {
            txtReader.mouseClicked(rawX, rawY, font);
            return true;
        }

        // 换算一次，下面全用它。super 那几句仍然给原始坐标：原版控件是按屏幕坐标摆的
        if (mode == Mode.ADDON_PAGE) updateAddonContext();
        final double mx = unscaledX(rawX);
        final double my = unscaledY(rawY);

        // 点在机身外＝收起手机，哪一页都一样。判定必须在分发之前：
        // 各页的 mouseClicked 一律 yield true 把点击吞掉，放到后面就永远轮不到
        if (!isInsidePhone(mx, my)) {
            if (inHomeFolder()) homeFolder.back(time);
            else onClose();
            return true;
        }

        // HUD 上抓着边框或状态栏 ＝ 挪位置，不是操作手机。必须在导航栏与各页分发之前：
        // 各页的 mouseClicked 一律把点击吞掉，放到后面就永远轮不到
        if (isOnHudHandle(mx, my)) {
            if (mode == Mode.ADDON_PAGE) { addonHost.cancelInput(); leaveFailedAddon(); }
            hudDragging = true;
            hudGrabX = (int) Math.round(rawX) - PhoneHudPlacement.originX(metrics, this.width, this.height);
            hudGrabY = (int) Math.round(rawY) - PhoneHudPlacement.originY(metrics, this.width, this.height);
            return true;
        }

        switch (PhoneChassis.hitTestNavBar(mx, my, phoneLeft, phoneTop, metrics)) {
            case BACK -> {
                // 主屏上按返回不关机
                goBackOneLevel();
                return true;
            }
            case HOME -> {
                if (inHomeFolder()) homeFolder.collapse(time);
                else returnHome();
                return true;
            }
            case TASKS -> {
                if (hudMode) PhoneHud.showFullscreen(this);
                else PhoneHud.showAsHud(this);
                return true;
            }
            case NONE -> { }
        }

        return switch (mode) {
            case CHANGELOG -> { changelogPage.mouseClicked(mx, my, button); yield true; }
            case MAIN -> {
                if (inHomeFolder()) {
                    homeFolder.click(mx, my, button, time);
                    yield true;
                }
                if (homeGrid.mousePressed(mx, my)) yield true;

                // 机身外的已经在上面收走了，到这儿必是机身内的空白处：横着拖是翻页
                homeGrid.pressBlank(mx, my);
                yield true;
            }
            case SETTINGS -> {
                settingsList.mouseClicked(mx, my, button);
                yield true;
            }
            case WALLPAPER_PICKER -> {
                if (wallpaperPicker.mouseClicked(button)) {
                    navigateTo(Mode.SETTINGS);
                }
                yield true;
            }
            case UI_SCALE -> {
                uiScalePage.mouseClicked(mx, my);
                yield true;
            }
            case HUD -> {
                hudPage.mouseClicked(mx, my);
                // 摆位置要占整个窗口，开不进这块屏幕里，见 PhoneHudEditor。
                // 把尺寸带过去：拖的那个框画的就是手上这一台，平板比手机大一圈
                if (hudPage.consumeEditRequest() && minecraft != null) {
                    minecraft.setScreen(new PhoneHudEditor(metrics));
                }
                yield true;
            }
            case FONT_COLOR_PICKER -> {
                if (fontColorPicker.mouseClicked(button)) {
                    navigateTo(Mode.SETTINGS);
                }
                yield true;
            }
            case APP_MANAGER -> {
                appManagerPage.mouseClicked(mx, my, button);
                IPhoneApp picked = appManagerPage.consumeSelection();
                if (picked != null) {
                    pendingManagedApp = picked;
                    navigateTo(Mode.APP_MANAGER_DETAIL);
                }
                yield true;
            }
            case APP_MANAGER_DETAIL -> {
                appManagerDetail.mouseClicked(mx, my, button);
                // 卸载完了那个 App 已经不在列表里，留在它的详情页上没有意义
                if (appManagerDetail.consumeBackRequest()) navigateTo(Mode.APP_MANAGER);
                yield true;
            }
            case MUSIC_PLAYER -> {
                musicPage.mouseClicked(mx, my, button);
                yield true;
            }
            case APP_STORE -> {
                appStore.mouseClicked(mx, my, button);
                AppInfo open = appStore.consumeOpenRequest();
                if (open != null) {
                    appDetail.open(open);
                    navigateTo(Mode.APP_DETAIL);
                }
                if (appStore.consumeCompanionRequest()) navigateTo(Mode.COMPANION_APPS);
                yield true;
            }
            case COMPANION_APPS -> {
                companionApps.mouseClicked(mx, my, button);
                yield true;
            }
            case ADDON_PAGE -> {
                // 是否消费决定捕获；空点击仍由手机屏蔽，不穿透。
                addonHost.click(mx, my, button);
                leaveFailedAddon();
                yield true;
            }
            case ABOUT, CLOCK, WEATHER -> {
                yield true;
            }
            case READER -> {
                // 按下只是按下：书架页上这一下可能是"打开这本"，也可能是"拖着排"，
                // 由 mouseReleased 定性，见 BookList.mouseReleased
                bookList.mouseClicked(mx, my, button);
                yield true;
            }
            case TXT_BOOK -> {
                txtReader.mouseClicked(mx, my, font);
                yield true;
            }
            case APP_DETAIL -> {
                appDetail.mouseClicked(mx, my, button);
                // 顺序不能反：先 navigateTo 的话 reset 会把刷新请求清掉
                if (appDetail.consumeInstalledRequest()) appStore.onInstalled();
                if (appDetail.consumeBackRequest()) navigateTo(Mode.APP_STORE);
                yield true;
            }
            case GALLERY -> {
                gallery.mouseClicked(mx, my, button);
                yield true;
            }
            case DEVICE_NAME -> {
                if (deviceNameEditor.mouseClicked(mx, my, button)) navigateTo(Mode.SETTINGS);
                yield true;
            }
            case VAULT -> {
                vaultPage.mouseClicked(mx, my, button);
                yield true;
            }
            case AUTHOR_KEY -> {
                authorKeyPage.mouseClicked(mx, my, button);
                yield true;
            }
            case CHAT -> {
                chatList.mouseClicked(mx, my, button);
                // 点了传送就关机，包由列表自己发
                if (chatList.consumeCloseRequest()) {
                    onClose();
                    yield true;
                }
                UUID open = chatList.consumeOpenRequest();
                if (open != null) {
                    pendingConversationFtbTeam = false;
                    pendingConversationPeer = open;
                    navigateTo(Mode.CHAT_CONVERSATION);
                }
                if (chatList.consumeContactsRequest()) navigateTo(Mode.CHAT_CONTACTS);
                if (chatList.consumeProfileRequest()) navigateTo(Mode.CHAT_PROFILE);
                UUID group = chatList.consumeGroupOpenRequest();
                if (group != null) { pendingConversationFtbTeam = false; pendingConversationPeer = group; navigateTo(Mode.CHAT_GROUP_CONVERSATION); }
                if (chatList.consumeFtbTeamOpenRequest()) {
                    UUID team = FtbTeamsChat.teamId();
                    if (team != null) {
                        pendingConversationFtbTeam = true;
                        pendingConversationPeer = team;
                        navigateTo(Mode.CHAT_GROUP_CONVERSATION);
                    }
                }
                yield true;
            }
            case CHAT_PROFILE, CHAT_PLAYER_PROFILE -> {
                chatProfile.mouseClicked(mx,my,button);
                var action=chatProfile.consumeAction();
                if (action!=null) navigateTo(switch(action) {
                    case CHATS -> Mode.CHAT;case CONTACTS -> Mode.CHAT_CONTACTS;
                    case BACK -> mode==Mode.CHAT_PLAYER_PROFILE?profileReturnMode:Mode.CHAT;
                });
                yield true;
            }
            case CHAT_CONTACTS -> {
                chatContacts.mouseClicked(mx, my, button);
                UUID peer = chatContacts.consumeOpenRequest();
                if (peer != null) { pendingConversationFtbTeam = false; pendingConversationPeer = peer; navigateTo(Mode.CHAT_CONVERSATION); }
                UUID group = chatContacts.consumeGroupOpenRequest();
                if (group != null) { pendingConversationFtbTeam = false; pendingConversationPeer = group; navigateTo(Mode.CHAT_GROUP_CONVERSATION); }
                UUID profile=chatContacts.consumeProfileRequest();
                if (profile!=null) openPlayerProfile(profile);
                ChatContacts.Action action = chatContacts.consumeAction();
                if (action != null) navigateTo(switch (action) {
                    case CHATS -> Mode.CHAT;
                    case ADD_CONTACT -> Mode.CHAT_ADD_CONTACT;
                    case NEW_FRIENDS -> Mode.CHAT_NEW_FRIENDS;
                    case PROFILE -> Mode.CHAT_PROFILE;
                });
                yield true;
            }
            case CHAT_NEW_FRIENDS -> { chatNewFriends.mouseClicked(mx, my, button); yield true; }
            case CHAT_GROUP_CREATE -> { chatGroupCreate.mouseClicked(mx, my, button); yield true; }
            case CHAT_GROUP_DETAILS -> {
                chatGroupDetails.mouseClicked(mx,my,button);
                UUID profile=chatGroupDetails.consumeProfileRequest();if (profile!=null) openPlayerProfile(profile);
                yield true;
            }
            case CHAT_ADD_CONTACT -> {
                chatAddContact.mouseClicked(mx, my, button);
                yield true;
            }
            case CHAT_CONVERSATION, CHAT_GROUP_CONVERSATION -> {
                chatConversation.mouseClicked(mx, my, button);
                if (chatConversation.consumeBackRequest()) {
                    navigateTo(chatReturnMode);
                    yield true;
                }
                if (chatConversation.consumeDetailsRequest()) {
                    if (chatConversation.isFtbTeam()) yield true;
                    if (chatConversation.isGroup()) navigateTo(Mode.CHAT_GROUP_DETAILS);
                    else openPlayerProfile(chatConversation.peer(),chatConversation.title());
                    yield true;
                }

                ChatAttachment attach = chatConversation.consumeAttachRequest();
                if (attach != null) {
                    switch (attach) {
                        case LOCATION -> chatConversation.sendLocation();
                        case IMAGE, STICKER -> {
                            // 先记下是谁：进挑东西那一页会 close 掉会话，对端就没了
                            pendingConversationPeer = chatConversation.peer();
                            navigateTo(attach == ChatAttachment.IMAGE ? Mode.CHAT_PHOTO_PICKER : Mode.CHAT_STICKER_PICKER);
                        }
                    }
                }
                yield true;
            }
            case CHAT_PHOTO_PICKER -> {
                chatPhotoPicker.mouseClicked(mx, my, button);
                sendPicked(chatPhotoPicker.consumeSelection());
                yield true;
            }
            case CHAT_STICKER_PICKER -> {
                chatStickerPicker.mouseClicked(mx, my, button);
                sendPicked(chatStickerPicker.consumeSelection());
                yield true;
            }
            case NOTES -> {
                notesList.mouseClicked(mx, my, button);
                Integer open = notesList.consumeOpenRequest();
                if (open != null) {
                    noteEditor.open(open);
                    navigateTo(Mode.NOTE_EDIT);
                } else if (notesList.consumeNewRequest()) {
                    noteEditor.openNew();
                    navigateTo(Mode.NOTE_EDIT);
                }
                yield true;
            }
            case NOTE_EDIT -> {
                noteEditor.mouseClicked(mx, my, button);
                if (noteEditor.consumeBackRequest()) navigateTo(Mode.NOTES);
                yield true;
            }
        };
    }

    /** 菜单点击与导航在同一事件内完成，不能把某个请求留给下一次普通点击。 */
    private static boolean dispatchChatHomeMenu(ChatList list, double mx, double my, int button,
                                                java.util.function.Consumer<Mode> navigate) {
        if (!list.contextMouseClicked(mx, my, button)) return false;
        boolean create = list.consumeCreateRequest();
        boolean add = list.consumeAddContactRequest();
        if (create) navigate.accept(Mode.CHAT_GROUP_CREATE);
        else if (add) navigate.accept(Mode.CHAT_ADD_CONTACT);
        return true;
    }

    @Override public void mouseMoved(double rawX, double rawY) {
        if (changelogPopup || movingApp()) return;
        if (mode == Mode.ADDON_PAGE && !hudDragging) {
            updateAddonContext();
            double mx = unscaledX(rawX), my = unscaledY(rawY);
            addonHost.move(mx, my);
            if (addonInteractive() && (addonHost.captured() || addonViewport().contains(mx, my)))
                callPage(p -> { p.mouseMoved(mx, my); return true; });
            leaveFailedAddon();
        }
        super.mouseMoved(rawX, rawY);
    }

    @Override
    public boolean mouseDragged(double rawX, double rawY, int button, double dx, double dy) {
        if (changelogPopup || transitioning()) return true;
        if (mode == Mode.CHAT && chatList.hasContextMenu()) return true;
        // 系统的机身拖动优先于附属内容拖动。
        if (hudDragging) {
            dragHudTo(rawX, rawY, false);
            return true;
        }
        // 附属拖动由 mouseMoved 产生，避免原版左键 drag 再发一遍。
        if (mode == Mode.ADDON_PAGE) {
            updateAddonContext();
            return addonHost.captured();
        }

        final double mx = unscaledX(rawX);
        final double my = unscaledY(rawY);
        // 位移也要除：拖一段真实距离，在放大的界面里对应的手机内距离要小一些
        final double scale = renderScale();
        final double ldx = dx / scale;
        final double ldy = dy / scale;

        if (inHomeFolder()) {
            FolderDrag outbound = homeFolder.drag(mx, my, button);
            if (outbound != null) continueFolderDrag(outbound, mx, my);
            return true;
        }
        if (mode == Mode.MAIN && button == 0 && homeGrid.mouseDragged(mx, my)) {
            return true;
        }

        if (mode == Mode.UI_SCALE && uiScalePage.mouseDragged(mx)) return true;
        if (mode == Mode.HUD && hudPage.mouseDragged(mx)) return true;

        // 书架页靠拖动排书
        if (mode == Mode.READER && bookList.mouseDragged(mx, my)) return true;

        if (inConversation() && chatConversation.mouseDragged(mx, my, button)) return true;

        // 多行输入框靠拖动选中文本，不转发的话选不了
        if (mode == Mode.NOTE_EDIT && noteEditor.mouseDragged(mx, my, button, ldx, ldy)) return true;
        return super.mouseDragged(rawX, rawY, button, dx, dy);
    }

    private void continueFolderDrag(FolderDrag outbound, double x, double y) {
        folderBackdrop.clearDesktop();
        homeGrid.continueFolderDrag(outbound, x, y, phoneLeft, phoneTop, metrics, font);
    }

    /** 松手才定性：主屏上这一下算"点开"还是"挪位置" */
    @Override
    public boolean mouseReleased(double rawX, double rawY, int button) {
        if (changelogPopup || transitioning()) return true;
        if (mode == Mode.CHAT && chatList.hasContextMenu()) return true;
        if (hudDragging) {
            hudDragging = false;
            dragHudTo(rawX, rawY, true);
            return true;
        }
        if (mode == Mode.ADDON_PAGE) {
            updateAddonContext();
            boolean consumed = addonHost.release(unscaledX(rawX), unscaledY(rawY), button);
            leaveFailedAddon();
            return consumed;
        }

        if (inConversation()
                && chatConversation.mouseReleased(unscaledX(rawX), unscaledY(rawY), button)) return true;

        if (mode == Mode.UI_SCALE) uiScalePage.mouseReleased();
        if (mode == Mode.HUD) hudPage.mouseReleased();

        if (inHomeFolder()) {
            double mx = unscaledX(rawX);
            double my = unscaledY(rawY);
            FolderDrag outbound = homeFolder.release(mx, my, button, app -> {
                var icon = homeFolder.launchIcon(mx, my, phoneLeft, phoneTop);
                launchFromIcon(app, icon, homeFolder.origin());
            });
            if (outbound != null) {
                continueFolderDrag(outbound, mx, my);
                homeGrid.mouseReleased(mx, my);
            }
            return true;
        }
        if (mode == Mode.MAIN && button == 0
                && homeGrid.mouseReleased(unscaledX(rawX), unscaledY(rawY))) {
            HomeArrangement.Entry entry = homeGrid.consumeOpenRequest();
            if (entry instanceof HomeArrangement.Folder folder) {
                var icon = homeGrid.iconFor(folder.id(), false);
                homeFolder.open(folder.id(), icon, metrics, AppTransitionRenderer.now());
                folderBackdrop.captureDesktop(homeGrid.cellBounds(icon));
            } else if (entry instanceof HomeArrangement.App app) {
                IPhoneApp launch = PhoneScreenRegistry.homeApp(app.id());
                if (launch != null) launchFromIcon(launch, homeGrid.iconFor(app.id(), false), null);
            }
            return true;
        }

        // 书架页同理：拖过就是排序，没拖过才是"打开这本"
        if (mode == Mode.READER && button == 0 && bookList.mouseReleased()) {
            BookRef book = bookList.consumeOpenRequest();
            // 打开之后接管屏幕的是那本书自己的界面，这一部手机就退下去了
            if (book != null) BookSources.open(book);
            return true;
        }
        return super.mouseReleased(rawX, rawY, button);
    }

    @Override
    protected boolean onScroll(double rawX, double rawY, double scrollX, double scrollY) {
        if (changelogPopup) {
            changelogDialog.scroll(unscaledX(rawX), unscaledY(rawY), scrollY);
            return true;
        }
        if (transitioning()) return true;
        // 全屏读书：翻页，与坐标无关
        if (fullscreenReading() && txtReader.mouseScrolled(scrollY, font)) return true;

        if (mode == Mode.ADDON_PAGE) updateAddonContext();
        final double mx = unscaledX(rawX);
        final double my = unscaledY(rawY);

        // 菜单可见时滚轮只关闭菜单，不能绕过模态层缩放或滚动底下页面。
        if (mode == Mode.CHAT && chatList.dismissContextMenu()) return true;
        if (inConversation() && chatConversation.dismissContextMenu()) return true;

        // HUD 上 Ctrl+滚轮 ＝ 改大小。普通滚轮照旧翻这一页的内容——那是滚轮的本职，
        // 抢过来的话相册、聊天记录、便签在 HUD 上就翻不动了。
        //
        // 有了修饰键就不必再挑地方：整部手机上哪儿滚都算。这一条要紧——缩小的时候机身
        // 跟着变小，光标很容易在半途落到手机外面，若还要求"必须停在某块区域上"，
        // 一次连续的缩小会滚到一半突然不动了。
        //
        // Ctrl 用原版的 hasControlDown()：它在 macOS 上认的是 Command，与本模组别处
        // 对修饰键的约定一致（见 ClientConfig 里 appHotkeys 那段注释）。
        if (scrollY != 0 && hudMode && hasControlDown()) {
            PhoneHudPlacement.setPercent(PhoneHudPlacement.percent()
                    + (scrollY > 0 ? PhoneHudPlacement.STEP_PERCENT
                                   : -PhoneHudPlacement.STEP_PERCENT));

            // 调大之后机身可能顶出窗口，拉回来。没顶出去时这一句不写盘，见 setPlacement
            PhoneHudPlacement.Placement p =
                    PhoneHudPlacement.clampIntoWindow(metrics, this.width, this.height);
            PhoneHudPlacement.setPlacement(p.anchor(), p.offsetX(), p.offsetY());
            return true;
        }

        if (mode == Mode.CHANGELOG) {
            changelogPage.scroll(mx, my, scrollY);
            return true;
        }
        if (inHomeFolder()) {
            homeFolder.scroll(scrollX, scrollY);
            return true;
        }
        if (mode == Mode.MAIN && homeGrid.mouseScrolled(scrollY)) return true;
        if (mode == Mode.GALLERY && gallery.mouseScrolled(scrollY)) return true;
        if (mode == Mode.CHAT && chatList.mouseScrolled(scrollY)) return true;
        if (mode == Mode.CHAT_CONTACTS && chatContacts.mouseScrolled(mx, my, scrollY)) return true;
        if (mode == Mode.CHAT_GROUP_CREATE && chatGroupCreate.mouseScrolled(mx, my, scrollY)) return true;
        if ((mode == Mode.CHAT_PROFILE || mode == Mode.CHAT_PLAYER_PROFILE) && chatProfile.mouseScrolled(mx,my,scrollY)) return true;
        if (mode == Mode.CHAT_GROUP_DETAILS && chatGroupDetails.mouseScrolled(mx, my, scrollY)) return true;
        if (mode == Mode.CHAT_NEW_FRIENDS && chatNewFriends.mouseScrolled(scrollY)) return true;
        if (mode == Mode.CHAT_ADD_CONTACT && chatAddContact.mouseScrolled(scrollY)) return true;
        if (inConversation() && chatConversation.mouseScrolled(scrollY)) return true;
        if (mode == Mode.CHAT_PHOTO_PICKER && chatPhotoPicker.mouseScrolled(scrollY)) return true;
        if (mode == Mode.CHAT_STICKER_PICKER && chatStickerPicker.mouseScrolled(scrollY)) return true;
        if (mode == Mode.NOTES && notesList.mouseScrolled(scrollY)) return true;
        if (mode == Mode.READER && bookList.mouseScrolled(scrollY)) return true;
        if (mode == Mode.TXT_BOOK && txtReader.mouseScrolled(scrollY, font)) return true;
        if (mode == Mode.MUSIC_PLAYER && musicPage.mouseScrolled(scrollY, my)) return true;
        if (mode == Mode.NOTE_EDIT && noteEditor.mouseScrolled(mx, my, scrollX, scrollY)) return true;
        // 设置那几页：1.9.1 之前一页都滚不动，内容超出一屏就再也看不到
        if (mode == Mode.WALLPAPER_PICKER && wallpaperPicker.mouseScrolled(scrollY)) return true;
        if (mode == Mode.APP_MANAGER && appManagerPage.mouseScrolled(scrollY)) return true;
        if (mode == Mode.APP_MANAGER_DETAIL && appManagerDetail.mouseScrolled(scrollY, font)) return true;
        if (mode == Mode.ABOUT && aboutPage.mouseScrolled(scrollY, font)) return true;
        if (mode == Mode.VAULT && vaultPage.mouseScrolled(scrollY, font)) return true;
        if (mode == Mode.AUTHOR_KEY && authorKeyPage.mouseScrolled(scrollY, font)) return true;
        if (mode == Mode.ADDON_PAGE) {
            boolean consumed = addonHost.scroll(mx, my, scrollX, scrollY);
            leaveFailedAddon();
            return consumed || addonViewport().contains(mx, my);
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (changelogPopup) {
            if (keyCode == 256) changelogPopup = false;
            return true;
        }
        // 打开时仍按原来的焦点规则分发键盘，避免在搜索框里输入 e 被当成背包键。
        if (closingApp() && keyCode != 256) return true;
        if (inHomeFolder() && homeFolder.keyPressed(keyCode, scanCode, modifiers, AppTransitionRenderer.now())) return true;
        if (keyCode == 256 && mode == Mode.MAIN && homeGrid.cancelDrag()) return true;
        if (mode == Mode.ADDON_PAGE) updateAddonContext();
        // App 管理页正等着玩家按一个键当快捷键。这一下不是在操作手机，是在绑键，
        // 所以要抢在下面 ESC 关机之前——在那一页上 ESC 的意思是"清除这个绑定"
        if (mode == Mode.APP_MANAGER_DETAIL && appManagerDetail.isCapturingKey()) {
            appManagerDetail.captureKey(keyCode, scanCode);
            return true;
        }
        if (mode == Mode.CHAT && chatList.hasContextMenu()) {
            if (keyCode == 256) chatList.dismissContextMenu();
            return true;
        }
        if (keyCode == 256 && inConversation() && chatConversation.dismissContextMenu()) return true;
        if (keyCode == 256) { // ESC
            // ESC 一下直接关机，不退层；退层交给导航栏 ◁
            onClose();
            return true;
        }
        // 带输入框的界面要抢在背包键之前，且无论是否消费都吃掉按键：打拼音一定会按到 e
        if (mode == Mode.DEVICE_NAME) {
            deviceNameEditor.keyPressed(keyCode, scanCode, modifiers);
            if (deviceNameEditor.consumeBackRequest()) navigateTo(Mode.SETTINGS);
            return true;
        }

        if (mode == Mode.APP_DETAIL && appDetail.keyPressed(keyCode, scanCode, modifiers)) return true;

        if (mode == Mode.VAULT) {
            vaultPage.keyPressed(keyCode, scanCode, modifiers);
            if (vaultPage.consumeBackRequest()) navigateTo(Mode.SETTINGS);
            return true;
        }
        if (inConversation()) {
            chatConversation.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (mode == Mode.CHAT && chatList.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (mode == Mode.CHAT_CONTACTS && chatContacts.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (mode == Mode.CHAT_GROUP_CREATE && chatGroupCreate.keyPressed(keyCode, scanCode, modifiers)) return true;
        if ((mode == Mode.CHAT_PROFILE || mode == Mode.CHAT_PLAYER_PROFILE) && chatProfile.keyPressed(keyCode,scanCode,modifiers)) return true;
        if (mode == Mode.CHAT_GROUP_DETAILS && chatGroupDetails.keyPressed(keyCode, scanCode, modifiers)) return true;
        if (mode == Mode.NOTE_EDIT) {
            noteEditor.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        // 书架顶上那条搜索栏一直握着焦点，这一页同样要整个吃掉按键
        if (mode == Mode.TXT_BOOK && txtReader.keyPressed(keyCode, font)) return true;

        if (mode == Mode.READER) {
            bookList.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        // 附属页面自称有输入框时同样要抢在背包键之前
        if (mode == Mode.ADDON_PAGE && pageCapturesKeyboard()) {
            addonHost.keyPressed(keyCode, scanCode, modifiers, true);
            leaveFailedAddon();
            return true;
        }

        if (minecraft != null && com.november.mcphone.platform.client.PhoneKeyInput.matches(minecraft.options.keyInventory,keyCode,scanCode)) {
            if (inHomeFolder()) homeFolder.back(AppTransitionRenderer.now());
            else if (mode != Mode.MAIN) returnHome();
            else onClose();
            return true;
        }
        // 相册方向键放最后，免得有人把背包键绑成方向键时被相册吃掉
        if (mode == Mode.GALLERY && gallery.keyPressed(keyCode)) return true;
        if (mode == Mode.CHAT_PHOTO_PICKER && chatPhotoPicker.keyPressed(keyCode)) return true;
        if (mode == Mode.CHAT_STICKER_PICKER && chatStickerPicker.keyPressed(keyCode)) return true;
        if (mode == Mode.ADDON_PAGE) {
            boolean consumed = addonHost.keyPressed(keyCode, scanCode, modifiers, false);
            leaveFailedAddon();
            if (consumed) return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (changelogPopup) return true;
        if (mode == Mode.ADDON_PAGE) {
            updateAddonContext();
            boolean consumed = addonHost.keyReleased(keyCode, scanCode, modifiers);
            leaveFailedAddon();
            if (consumed) return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    /** 26.1 的码点事件直接走此入口；老目标继续经 char 重载送入页面。 */
    public boolean charTyped(int codePoint, int modifiers) {
        if (changelogPopup || closingApp()) return true;
        if (inHomeFolder()) { homeFolder.charTyped(codePoint, modifiers); return true; }
        if (mode == Mode.ADDON_PAGE) {
            updateAddonContext();
            return addonInteractive() && callPage(p -> p.charTyped(codePoint, modifiers));
        }
        return super.charTyped(codePoint, modifiers);
    }

    /** 字符提交；粘贴快捷键由 keyPressed 和文本控件处理。 */
    @Override
    public boolean charTyped(char c, int modifiers) {
        if (changelogPopup || closingApp()) return true;
        if (inHomeFolder()) { homeFolder.charTyped(c, modifiers); return true; }
        if (mode == Mode.CHAT && chatList.hasContextMenu()) return true;
        if (mode == Mode.ADDON_PAGE) {
            updateAddonContext();
            if (addonInteractive() && callPage(p -> p.charTyped((int) c, modifiers))) return true;
        }
        if (mode == Mode.DEVICE_NAME && deviceNameEditor.charTyped(c, modifiers)) return true;
        if (mode == Mode.VAULT && vaultPage.charTyped(c, modifiers)) return true;
        // 「作者密钥变了」那一档要抄指纹（§12.4）
        if (mode == Mode.APP_DETAIL && appDetail.charTyped(c, modifiers)) return true;
        if (inConversation() && chatConversation.charTyped(c, modifiers)) return true;
        if (mode == Mode.CHAT && chatList.charTyped(c, modifiers)) return true;
        if (mode == Mode.CHAT_CONTACTS && chatContacts.charTyped(c, modifiers)) return true;
        if (mode == Mode.CHAT_GROUP_CREATE && chatGroupCreate.charTyped(c, modifiers)) return true;
        if ((mode == Mode.CHAT_PROFILE || mode == Mode.CHAT_PLAYER_PROFILE) && chatProfile.charTyped(c,modifiers)) return true;
        if (mode == Mode.CHAT_GROUP_DETAILS && chatGroupDetails.charTyped(c, modifiers)) return true;
        if (mode == Mode.NOTE_EDIT && noteEditor.charTyped(c, modifiers)) return true;
        if (mode == Mode.READER && bookList.charTyped(c, modifiers)) return true;
        return super.charTyped(c, modifiers);
    }

    @Override public void onClose() { super.onClose(); }

    /** 用 removed() 而不是 onClose()：被别的界面顶掉时 onClose 不触发 */
    @Override
    public void removed() {
        // HUD 暂时退出交互仍继续显示，但必须结束其按键与拖动会话。
        addonHost.interactive(false);
        homeGrid.cancelInput();
        homeFolder.cancelInput();
        hudDragging = false;
        // HUD 上那部手机是【一直开着】的：松开 Alt、或者从书架点开一本书把它顶掉，都只是
        // 它不再是 mc.screen —— 人还在副手上拿着，屏幕也还亮着。这时候真去拆，聊天会话、
        // 相册贴图、附属页面会全部收掉，下一帧 HUD 画出来的是一部刚开机的手机，玩家眼里
        // 就是"手机自己跳回主屏了"。
        // 它真正的关机在离开副手时，由 PhoneHud 调 shutdown()
        if (!hudOwned) shutdown();
        super.removed();
    }

    /**
     * 真的关机 —— 存会话、放资源、通知附属页面。
     *
     * 只该有两个调用方：{@link #removed()}（普通那副面孔被关掉）与 {@link PhoneHud}
     * （手机离开副手）。它不是幂等的，重复调会把已经清过的状态再清一遍。
     */
    void shutdown() {
        boolean returningHome = closingApp();
        appMotion = null;
        folderBackdrop.close();
        homeGrid.cancelInput();
        homeFolder.close();
        // 屏幕在别人眼里亮不亮不必在这儿管：那是 PhoneScreenOnSync 每 tick 自己算的，
        // 这部手机从 mc.screen / PhoneHud 上消失，下一 tick 它自然就灭了

        // 先记再关：下面这几个 close() 会把页面状态清掉
        // 正在读的那本 txt 记成书架：那一页攥着整本书的文本，关机时必须放掉
        // （见 TxtReaderPage.close），下次开机没有可续的东西，停在书架上最贴近。
        // 这一步在这里做而不在 PhoneSession 里：TXT_BOOK 这个常量只有本目标有
        Mode savedMode = returningHome ? Mode.MAIN : mode == Mode.TXT_BOOK ? Mode.READER
                : (mode == Mode.CHAT_PLAYER_PROFILE ? profileReturnMode : mode == Mode.CHAT_ADD_CONTACT ? chatReturnMode : (mode == Mode.CHAT_PHOTO_PICKER || mode == Mode.CHAT_STICKER_PICKER ? conversationMode() : mode));
        PhoneSession.save(location, savedMode, pendingConversationPeer,
                savedMode == Mode.CHAT_GROUP_CONVERSATION && (pendingConversationFtbTeam || chatConversation.isFtbTeam()));

        if (mode == Mode.GALLERY) gallery.close();
        if (mode == Mode.CHAT_PHOTO_PICKER) chatPhotoPicker.close();
        if (mode == Mode.CHAT_STICKER_PICKER) chatStickerPicker.close();
        if (chatConversation.peer()!=null) chatConversation.close();
        if (mode == Mode.CHAT) chatList.close();
        if (mode == Mode.CHAT_CONTACTS) chatContacts.close();
        if (mode == Mode.CHAT_NEW_FRIENDS) chatNewFriends.close();
        if (mode == Mode.CHAT_GROUP_CREATE) chatGroupCreate.close();
        if (mode == Mode.CHAT_GROUP_DETAILS) chatGroupDetails.close();
        if (mode == Mode.CHAT_PROFILE || mode == Mode.CHAT_PLAYER_PROFILE) chatProfile.close();

        // 图片消息的贴图只在手机开着时有用。留到关机才放，是因为"会话 → 列表 → 会话"
        // 是常有的来回，每次都放掉等于每次回来重下一遍
        ChatImageCache.clear();
        if (mode == Mode.NOTE_EDIT) noteEditor.close();
        if (mode == Mode.TXT_BOOK) txtReader.close();

        // 口令输入也在"关机必抹"之列：HUD 那副面孔不经过 navigateTo，不在这里关就还留在内存里
        vaultPage.close();

        // 关手机、被顶掉、退出世界都不经过 navigateTo，IPhonePage.onClose() "一定会被调用"靠这一行兑现
        closeAddonPage();
    }

    @Override public boolean isPauseScreen() { return false; }

    //  HUD 那副面孔 —— 全部由同包的 PhoneHud 驱动，见那边的类注释

    /** 交给 PhoneHud 托管：从此它的关机由那边负责，见 {@link #removed()} */
    void adoptByHud() {
        this.hudOwned = true;
        setHudMode(true);
    }

    /** 同一实例交回全屏：保留页面，由 removed() 在真正关闭时释放资源。 */
    void releaseFromHud() {
        this.hudOwned = false;
        setHudMode(false);
    }

    /** 画在 HUD 那个角上（true）还是屏幕正中（false） */
    void setHudMode(boolean value) {
        if (this.hudMode == value) return;
        this.hudMode = value;
        // 全屏那副面孔不认这套坐标，拖到一半被切过去的话下一次点击会按旧的抓点算
        hudDragging = false;
        invalidateLayout();
    }

    boolean isHudMode() { return hudMode; }

    /** 这一部手机在玩家身上的什么地方。PhoneHud 据此判断它还在不在 */
    PhoneLocation location() { return location; }

    /**
     * 手机换地方了 —— 背包里挪了格、从饰品栏取到手上。
     *
     * 只有 {@link PhoneHud} 会调：把位置改过来，而不是把手机关掉重开。重开的代价是
     * 玩家正看着的那一页会退回主屏，而他做的只不过是整理了一下背包。
     */
    void relocate(PhoneLocation moved) {
        if (moved == null) return;
        this.location = moved;

        // 换了位置就可能换了机器：收进背包的是手机，饰品栏里接着用的是平板
        syncDevice();

        // 从背包挪到手上（或者反过来）时亮着的那件物品跟着换 —— 这儿不必通知谁，
        // PhoneScreenOnSync 每 tick 读的就是上面这个 location 字段
    }

    /**
     * 位置没变，但那一格里的东西可能换了 —— 把屏幕尺寸对回来。
     *
     * 副手上挂着平板，玩家按 F 把它与主手的手机换了个个儿：位置仍是"副手"，
     * {@link PhoneHud} 那条路因此不会调 {@link #relocate}，而屏幕尺寸已经该变了。
     * 由 PhoneHud 每 tick 叫一次（就是取一格物品，比维护一套失效通知便宜）。
     *
     * 尺寸真变了才置脏：布局本来是有缓存的，每 tick 无脑作废等于取消了那份缓存。
     */
    void syncDevice() {
        DeviceMetrics now = metricsAt(location);
        if (now.equals(this.metrics)) return;
        if (closingApp()) navigateTo(Mode.MAIN);
        appMotion = null;
        homeFolder.close();
        this.metrics = now;
        invalidateLayout();
    }
}
