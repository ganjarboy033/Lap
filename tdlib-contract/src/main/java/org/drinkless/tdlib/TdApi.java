package org.drinkless.tdlib;

/**
 * Compile-only Java signature contract verified line-by-line against
 * third_party/tdlib/td/generate/scheme/td_api.tl from NEXORA-NEW.
 * Excluded from DEX/APK packaging via Gradle compileOnly.
 */
@SuppressWarnings({"unused", "WeakerAccess"})
public final class TdApi {
    private TdApi() {
    }

    public abstract static class Object {
        public abstract int getConstructor();
    }

    public abstract static class Function<R extends Object> extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Ok extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Error extends Object {
        public int code;
        public String message = "";

        public Error() {
        }

        public Error(int code, String message) {
            this.code = code;
            this.message = message;
        }

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public abstract static class Update extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class UpdateAuthorizationState extends Update {
        public AuthorizationState authorizationState;
    }

    public static class UpdateFile extends Update {
        public File file;
    }

    public static class UpdateMessageSendSucceeded extends Update {
        public Message message;
        public long oldMessageId;
    }

    public static class UpdateMessageSendFailed extends Update {
        public Message message;
        public long oldMessageId;
        public Error error;
    }

    public abstract static class AuthorizationState extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class AuthorizationStateWaitTdlibParameters extends AuthorizationState {
    }

    public static class AuthorizationStateWaitPhoneNumber extends AuthorizationState {
    }

    public abstract static class AuthenticationCodeType extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class AuthenticationCodeInfo extends Object {
        public String phoneNumber = "";
        public AuthenticationCodeType type;
        public int timeout;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class AuthorizationStateWaitCode extends AuthorizationState {
        public AuthenticationCodeInfo codeInfo;
    }

    public static class AuthorizationStateWaitOtherDeviceConfirmation extends AuthorizationState {
        public String link = "";
    }

    public static class AuthorizationStateWaitPassword extends AuthorizationState {
        public String passwordHint = "";
    }

    public static class TextEntity extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class FormattedText extends Object {
        public String text = "";
        public TextEntity[] entities = new TextEntity[0];

        public FormattedText() {
        }

        public FormattedText(String text, TextEntity[] entities) {
            this.text = text;
            this.entities = entities;
        }

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class TermsOfService extends Object {
        public FormattedText text;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class AuthorizationStateWaitRegistration extends AuthorizationState {
        public TermsOfService termsOfService;
    }

    public static class AuthorizationStateWaitEmailAddress extends AuthorizationState {
    }

    public static class AuthorizationStateWaitEmailCode extends AuthorizationState {
    }

    public static class AuthorizationStateReady extends AuthorizationState {
    }

    public static class AuthorizationStateLoggingOut extends AuthorizationState {
    }

    public static class AuthorizationStateClosing extends AuthorizationState {
    }

    public static class AuthorizationStateClosed extends AuthorizationState {
    }

    public static class SetLogVerbosityLevel extends Function<Ok> {
        public int newVerbosityLevel;

        public SetLogVerbosityLevel() {
        }

        public SetLogVerbosityLevel(int newVerbosityLevel) {
            this.newVerbosityLevel = newVerbosityLevel;
        }
    }

    public static class SetTdlibParameters extends Function<Ok> {
        public boolean useTestDc;
        public String databaseDirectory;
        public String filesDirectory;
        public byte[] databaseEncryptionKey;
        public boolean useFileDatabase;
        public boolean useChatInfoDatabase;
        public boolean useMessageDatabase;
        public boolean useSecretChats;
        public int apiId;
        public String apiHash;
        public String systemLanguageCode;
        public String deviceModel;
        public String systemVersion;
        public String applicationVersion;
    }

    public static class Close extends Function<Ok> {
    }

    public static class LogOut extends Function<Ok> {
    }

    public static class TestNetwork extends Function<Ok> {
    }

    public static class PhoneNumberAuthenticationSettings extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class SetAuthenticationPhoneNumber extends Function<Ok> {
        public SetAuthenticationPhoneNumber(String phoneNumber, PhoneNumberAuthenticationSettings settings) {
        }
    }

    public static class RequestQrCodeAuthentication extends Function<Ok> {
        public RequestQrCodeAuthentication(long[] otherUserIds) {
        }
    }

    public static class CheckAuthenticationCode extends Function<Ok> {
        public CheckAuthenticationCode(String code) {
        }
    }

    public abstract static class ResendCodeReason extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ResendAuthenticationCode extends Function<Ok> {
        public ResendAuthenticationCode(ResendCodeReason reason) {
        }
    }

    public static class CheckAuthenticationPassword extends Function<Ok> {
        public CheckAuthenticationPassword(String password) {
        }
    }

    public static class RegisterUser extends Function<Ok> {
        public RegisterUser(String firstName, String lastName, boolean disableNotification) {
        }
    }

    public static class SetAuthenticationEmailAddress extends Function<Ok> {
        public SetAuthenticationEmailAddress(String emailAddress) {
        }
    }

    public abstract static class EmailAddressAuthentication extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class EmailAddressAuthenticationCode extends EmailAddressAuthentication {
        public EmailAddressAuthenticationCode(String code) {
        }
    }

    public static class CheckAuthenticationEmailCode extends Function<Ok> {
        public CheckAuthenticationEmailCode(EmailAddressAuthentication code) {
        }
    }

    public abstract static class ProxyType extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ProxyTypeSocks5 extends ProxyType {
        public String username = "";
        public String password = "";

        public ProxyTypeSocks5() {
        }

        public ProxyTypeSocks5(String username, String password) {
            this.username = username;
            this.password = password;
        }
    }

    public static class ProxyTypeMtproto extends ProxyType {
        public String secret = "";

        public ProxyTypeMtproto() {
        }

        public ProxyTypeMtproto(String secret) {
            this.secret = secret;
        }
    }

    public static class Proxy extends Object {
        public String server = "";
        public int port;
        public ProxyType type;

        public Proxy() {
        }

        public Proxy(String server, int port, ProxyType type) {
            this.server = server;
            this.port = port;
            this.type = type;
        }

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class AddedProxy extends Object {
        public int id;
        public int lastUsedDate;
        public boolean isEnabled;
        public String comment = "";
        public Proxy proxy;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class AddProxy extends Function<AddedProxy> {
        public AddProxy(Proxy proxy, boolean enable, String comment) {
        }
    }

    public static class DisableProxy extends Function<Ok> {
    }

    public static class Usernames extends Object {
        public String[] activeUsernames = new String[0];
        public String[] disabledUsernames = new String[0];
        public String editableUsername = "";
        public String[] collectibleUsernames = new String[0];
        public String secondaryUsername = "";

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class User extends Object {
        public long id;
        public String firstName = "";
        public String lastName = "";
        public Usernames usernames;
        public String phoneNumber = "";

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class UserFullInfo extends Object {
        public FormattedText bio;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetMe extends Function<User> {
    }

    public static class GetUser extends Function<User> {
        public GetUser(long userId) {
        }
    }

    public static class GetUserFullInfo extends Function<UserFullInfo> {
        public GetUserFullInfo(long userId) {
        }
    }

    public abstract static class ChatType extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ChatTypePrivate extends ChatType {
        public long userId;
    }

    public static class ChatTypeBasicGroup extends ChatType {
        public long basicGroupId;
    }

    public static class ChatTypeSupergroup extends ChatType {
        public long supergroupId;
        public boolean isChannel;
    }

    public static class ChatPhotoInfo extends Object {
        public File small;
        public File big;
        public boolean hasAnimation;
        public boolean isPersonal;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Chat extends Object {
        public long id;
        public ChatType type;
        public String title = "";
        public ChatPhotoInfo photo;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Chats extends Object {
        public int totalCount;
        public long[] chatIds = new long[0];

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public abstract static class ChatList extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ChatListMain extends ChatList {
    }

    public static class ChatListArchive extends ChatList {
    }

    public static class LoadChats extends Function<Ok> {
        public LoadChats(ChatList chatList, int limit) {
        }
    }

    public static class GetChats extends Function<Chats> {
        public GetChats(ChatList chatList, int limit) {
        }
    }

    public static class GetChat extends Function<Chat> {
        public GetChat(long chatId) {
        }
    }

    public static class SearchPublicChat extends Function<Chat> {
        public SearchPublicChat(String username) {
        }
    }

    public static class CreatePrivateChat extends Function<Chat> {
        public CreatePrivateChat(long userId, boolean force) {
        }
    }

    public static class ChatLocation extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class CreateNewSupergroupChat extends Function<Chat> {
        public CreateNewSupergroupChat(
            String title,
            boolean isForum,
            boolean isChannel,
            String description,
            ChatLocation location,
            int messageAutoDeleteTime,
            boolean forImport
        ) {
        }
    }

    public static class ChatAdministratorRights extends Object {
        public boolean canPostMessages;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public abstract static class ChatMemberStatus extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ChatMemberStatusCreator extends ChatMemberStatus {
    }

    public static class ChatMemberStatusAdministrator extends ChatMemberStatus {
        public ChatAdministratorRights rights = new ChatAdministratorRights();
    }

    public static class ChatMemberStatusMember extends ChatMemberStatus {
    }

    public static class ChatMemberStatusLeft extends ChatMemberStatus {
    }

    public static class ChatMemberStatusBanned extends ChatMemberStatus {
    }

    public static class BasicGroup extends Object {
        public long id;
        public int memberCount;
        public ChatMemberStatus status;
        public boolean isActive;
        public long upgradedToSupergroupId;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetBasicGroup extends Function<BasicGroup> {
        public GetBasicGroup(long basicGroupId) {
        }
    }

    public static class BasicGroupFullInfo extends Object {
        public String description = "";

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetBasicGroupFullInfo extends Function<BasicGroupFullInfo> {
        public GetBasicGroupFullInfo(long basicGroupId) {
        }
    }

    public static class Supergroup extends Object {
        public long id;
        public Usernames usernames;
        public int date;
        public ChatMemberStatus status;
        public int memberCount;
        public boolean isChannel;
        public boolean isBroadcastGroup;
        public boolean isForum;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetSupergroup extends Function<Supergroup> {
        public GetSupergroup(long supergroupId) {
        }
    }

    public static class SupergroupFullInfo extends Object {
        public String description = "";
        public int memberCount;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetSupergroupFullInfo extends Function<SupergroupFullInfo> {
        public GetSupergroupFullInfo(long supergroupId) {
        }
    }

    public static class ForumTopicIcon extends Object {
        public int color;
        public long customEmojiId;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ForumTopicInfo extends Object {
        public long chatId;
        public int forumTopicId;
        public String name = "";
        public ForumTopicIcon icon;
        public int creationDate;
        public MessageSender creatorId;
        public boolean isGeneral;
        public boolean isOutgoing;
        public boolean isClosed;
        public boolean isHidden;
        public boolean isNameImplicit;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ForumTopic extends Object {
        public ForumTopicInfo info;
        public Message lastMessage;
        public long order;
        public boolean isPinned;
        public int unreadCount;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class ForumTopics extends Object {
        public int totalCount;
        public ForumTopic[] topics = new ForumTopic[0];

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetForumTopics extends Function<ForumTopics> {
        public GetForumTopics(
            long chatId,
            String query,
            int offsetDate,
            long offsetMessageId,
            int offsetForumTopicId,
            int limit
        ) {
        }
    }

    public static class LocalFile extends Object {
        public String path = "";
        public boolean canBeDownloaded;
        public boolean canBeDeleted;
        public boolean isDownloadingActive;
        public boolean isDownloadingCompleted;
        public long downloadOffset;
        public long downloadedPrefixSize;
        public long downloadedSize;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class RemoteFile extends Object {
        public String id = "";
        public String uniqueId = "";
        public boolean isUploadingActive;
        public boolean isUploadingCompleted;
        public long uploadedSize;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class File extends Object {
        public int id;
        public long size;
        public long expectedSize;
        public LocalFile local = new LocalFile();
        public RemoteFile remote = new RemoteFile();

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class DownloadFile extends Function<File> {
        public DownloadFile(int fileId, int priority, long offset, long limit, boolean synchronous) {
        }
    }

    public static class CancelDownloadFile extends Function<Ok> {
        public CancelDownloadFile(int fileId, boolean onlyIfPending) {
        }
    }

    public static class DeleteFile extends Function<Ok> {
        public DeleteFile(int fileId) {
        }
    }

    public static class Document extends Object {
        public String fileName = "";
        public String mimeType = "";
        public File document = new File();

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Video extends Object {
        public int duration;
        public int width;
        public int height;
        public String fileName = "";
        public String mimeType = "";
        public File video = new File();

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Audio extends Object {
        public int duration;
        public String fileName = "";
        public String mimeType = "";
        public File audio = new File();

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class PhotoSize extends Object {
        public File photo = new File();
        public int width;
        public int height;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Photo extends Object {
        public PhotoSize[] sizes = new PhotoSize[0];

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public abstract static class MessageSender extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class MessageSenderUser extends MessageSender {
        public long userId;
    }

    public static class MessageSenderChat extends MessageSender {
        public long chatId;
    }

    public abstract static class MessageContent extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class MessageText extends MessageContent {
        public FormattedText text;
    }

    public static class MessageDocument extends MessageContent {
        public Document document = new Document();
        public FormattedText caption;
    }

    public static class MessageVideo extends MessageContent {
        public Video video = new Video();
        public FormattedText caption;
    }

    public static class MessageAudio extends MessageContent {
        public Audio audio = new Audio();
        public FormattedText caption;
    }

    public static class MessagePhoto extends MessageContent {
        public Photo photo = new Photo();
        public FormattedText caption;
    }

    public static class Message extends Object {
        public long id;
        public MessageSender senderId;
        public long chatId;
        public int date;
        public MessageContent content;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class Messages extends Object {
        public int totalCount;
        public Message[] messages = new Message[0];

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class FoundChatMessages extends Object {
        public int totalCount;
        public Message[] messages = new Message[0];
        public long nextFromMessageId;

        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class GetChatHistory extends Function<Messages> {
        public GetChatHistory(long chatId, long fromMessageId, int offset, int limit, boolean onlyLocal) {
        }
    }

    public abstract static class SearchMessagesFilter extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class SearchChatMessages extends Function<FoundChatMessages> {
        public SearchChatMessages(
            long chatId,
            MessageTopic topicId,
            String query,
            MessageSender senderId,
            long fromMessageId,
            int offset,
            int limit,
            SearchMessagesFilter filter
        ) {
        }
    }

    public static class DeleteMessages extends Function<Ok> {
        public DeleteMessages(long chatId, long[] messageIds, boolean revoke) {
        }
    }

    public abstract static class InputFile extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class InputFileLocal extends InputFile {
        public String path;

        public InputFileLocal(String path) {
            this.path = path;
        }
    }

    public static class InputThumbnail extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public abstract static class InputMessageContent extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class InputDocument extends InputMessageContent {
        public InputFile document;
        public InputThumbnail thumbnail;
        public boolean disableContentTypeDetection;

        public InputDocument(InputFile document, InputThumbnail thumbnail, boolean disableContentTypeDetection) {
            this.document = document;
            this.thumbnail = thumbnail;
            this.disableContentTypeDetection = disableContentTypeDetection;
        }
    }

    public static class InputMessageDocument extends InputMessageContent {
        public InputDocument document;
        public FormattedText caption;

        public InputMessageDocument(InputDocument document, FormattedText caption) {
            this.document = document;
            this.caption = caption;
        }
    }

    public abstract static class MessageTopic extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class MessageTopicForum extends MessageTopic {
        public int forumTopicId;

        public MessageTopicForum(int forumTopicId) {
            this.forumTopicId = forumTopicId;
        }
    }

    public abstract static class InputMessageReplyTo extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class MessageSendOptions extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public abstract static class ReplyMarkup extends Object {
        @Override
        public int getConstructor() {
            return 0;
        }
    }

    public static class SendMessage extends Function<Message> {
        public SendMessage(
            long chatId,
            MessageTopic topicId,
            InputMessageReplyTo replyTo,
            MessageSendOptions options,
            ReplyMarkup replyMarkup,
            InputMessageContent inputMessageContent
        ) {
        }
    }

    public static class ForwardMessages extends Function<Messages> {
        public ForwardMessages(
            long chatId,
            MessageTopic topicId,
            long fromChatId,
            long[] messageIds,
            MessageSendOptions options,
            boolean sendCopy,
            boolean removeCaption
        ) {
        }
    }
}
