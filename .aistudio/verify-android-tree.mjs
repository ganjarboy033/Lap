import fs from 'node:fs';
import path from 'node:path';

const required = [
  'settings.gradle.kts',
  'build.gradle.kts',
  'gradle/libs.versions.toml',
  'app/build.gradle.kts',
  'tdlib-contract/build.gradle.kts',
  'tdlib-contract/src/main/java/org/drinkless/tdlib/Client.java',
  'tdlib-contract/src/main/java/org/drinkless/tdlib/TdApi.java',
  'third_party/tdlib/td/generate/scheme/td_api.tl',
  'third_party/tdlib/example/android/build-tdlib.sh',
  'app/src/main/AndroidManifest.xml',
  'app/src/main/java/com/kruzenlab/nexoracloud/MainActivity.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/core/BiometricLockHelper.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/data/local/LocalFileDatabase.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/data/local/LocalStorageInspector.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/data/cache/ThumbnailCacheManager.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/data/cache/NexoraCacheManager.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/data/backup/NexoraBackup.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/tdlib/TdClient.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/tdlib/TelegramCloudContract.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/tdlib/TdCloud.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/tdlib/TelegramAuthViewModel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/telegram/TelegramAuthScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/telegram/TelegramExplorerViewModel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/telegram/TelegramExplorerScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/theme/LavenderThemes.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/theme/NexoraTheme.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/navigation/NexoraNavigation.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/home/HomeScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/drive/DriveViewModel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/drive/DriveScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/gallery/GalleryViewModel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/gallery/GalleryScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/viewer/NexoraViewer.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/screens/LocalStorageManagerCard.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/screens/SettingsScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/tools/ToolsViewModel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/tools/GlobalSearchPanel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/tools/StorageAndDuplicatePanels.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/tools/BackupAndIntegrityPanels.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/tools/ToolsSuiteScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/transfer/NexoraTransferControl.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/transfer/NexoraTransfers.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/transfer/CloudTransferWorker.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/transfers/TransferViewModel.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/transfers/BatchUploadReviewScreen.kt',
  'app/src/main/java/com/kruzenlab/nexoracloud/ui/transfers/TransferCenterScreen.kt',
  '.github/workflows/build.yml',
  'README.md',
  'ARCHITECTURE.md',
  'FEATURE_STATUS.md'
];

const missing = required.filter((rel) => !fs.existsSync(path.join(process.cwd(), rel)));
if (missing.length > 0) {
  console.error('Missing required Android files:\n' + missing.join('\n'));
  process.exit(1);
}

console.log(`Verified ${required.length} core NEXORA CLOUD Android project files.`);
