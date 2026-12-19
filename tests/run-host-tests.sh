#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
base='app/src/main/java/com/ferra/directchat'
m=https://repo.maven.apache.org/maven2
for artifact in secp256k1-kmp-jvm secp256k1-kmp-jni-common secp256k1-kmp-jni-jvm-extract secp256k1-kmp-jni-jvm-linux; do
  curl -fsSL "$m/fr/acinq/secp256k1/$artifact/0.19.0/$artifact-0.19.0.jar" -o "$tmp/$artifact.jar"
done
curl -fsSL "$m/org/jetbrains/kotlin/kotlin-stdlib/2.1.21/kotlin-stdlib-2.1.21.jar" -o "$tmp/kotlin.jar"
curl -fsSL "$m/com/google/zxing/core/3.5.3/core-3.5.3.jar" -o "$tmp/zxing.jar"
cp="$(find "$tmp" -name '*.jar' | paste -sd:)"
if command -v javac >/dev/null 2>&1; then compiler=javac; else compiler="java -m jdk.compiler/com.sun.tools.javac.Main"; fi
$compiler -encoding UTF-8 -cp "$cp" -d "$tmp" "$base/Alias.java" "$base/SignalCrypto.java" "$base/BlobStore.java" "$base/FileWire.java" "$base/CardCodec.java" "$base/TransferEngine.java" "$base/OnionId.java" "$base/TorInvite.java" "$base/StatusWire.java" "$base/TorCipher.java" "$base/TorHandshake.java" "$base/SocksOnion.java" "$base/DialStatus.java" "$base/TorControl.java" tests/OnionProtocolTest.java tests/SecurityAuditTest.java tests/ParallelTransferTest.java tests/TorDaemonHostTest.java "$base/GallerySelection.java" tests/GallerySelectionTest.java "$base/GalleryRecent.java" tests/StatusGalleryTest.java tests/LegacyHandshake.java tests/StatusInteropTest.java "$base/LocationPacket.java" "$base/OfflineGeo.java" "$base/ShortCodeFormat.java" "$base/InviteLink.java" tests/OfflineInviteTest.java "$base/DeleteWire.java" "$base/NoticeContent.java" tests/V12Handshake.java tests/DeleteNotificationTest.java "$base/GroupWire.java" tests/V13Handshake.java tests/GroupMeshTest.java "$base/IntroWire.java" "$base/IntroBook.java" "$base/IntroFlow.java" tests/V14Handshake.java tests/ExpansionTest.java "$base/ShareRules.java" tests/ShareImportTest.java "$base/ReactionWire.java" "$base/ProtectionRules.java" "$base/ProtectionFeed.java" tests/V16FeatureTest.java tests/LegacyTransferEngine.java "$base/DeepScanner.java" tests/DeepScannerTest.java "$base/SetupWizard.java" tests/SetupWizardTest.java "$base/AtlasGeo.java" tests/AtlasGeoTest.java tests/LargeTransferTest.java tests/ConnectionDiagnosticsTest.java "$base/MenuPlacement.java" tests/MenuPlacementTest.java tests/IntroManagementTest.java "$base/AttachmentMime.java" "$base/SeekableBlobReader.java" tests/AttachmentOpeningTest.java "$base/BackgroundDelivery.java" tests/BackgroundDeliveryTest.java "$base/OutboxPolicy.java" tests/OutboxPolicyTest.java "$base/ActivityWire.java" tests/V27Handshake.java tests/ActivityWireTest.java "$base/ComposerPolicy.java" tests/ComposerPolicyTest.java "$base/BootPolicy.java" tests/BootPolicyTest.java "$base/DeliveryUi.java" "$base/ContactProfile.java" tests/DeliveryUiTest.java "$base/BackupCipher.java" "$base/ChatDates.java" tests/BackupCipherTest.java
java -cp "$tmp:$cp" com.ferra.directchat.OnionProtocolTest
java -cp "$tmp:$cp" com.ferra.directchat.SecurityAuditTest
java -cp "$tmp:$cp" com.ferra.directchat.ParallelTransferTest
java -cp "$tmp:$cp" com.ferra.directchat.GallerySelectionTest
java -cp "$tmp:$cp" com.ferra.directchat.StatusGalleryTest
java -cp "$tmp:$cp" com.ferra.directchat.StatusInteropTest
java -cp "$tmp:$cp" com.ferra.directchat.OfflineInviteTest
java -cp "$tmp:$cp" com.ferra.directchat.DeleteNotificationTest
java -cp "$tmp:$cp" com.ferra.directchat.GroupMeshTest
java -cp "$tmp:$cp" com.ferra.directchat.ExpansionTest
java -cp "$tmp:$cp" com.ferra.directchat.ShareImportTest
java -cp "$tmp:$cp" com.ferra.directchat.V16FeatureTest
java -cp "$tmp:$cp" com.ferra.directchat.DeepScannerTest
java -cp "$tmp:$cp" com.ferra.directchat.SetupWizardTest
java -cp "$tmp:$cp" com.ferra.directchat.AtlasGeoTest
java -cp "$tmp:$cp" com.ferra.directchat.LargeTransferTest
java -cp "$tmp:$cp" com.ferra.directchat.ConnectionDiagnosticsTest
java -cp "$tmp:$cp" com.ferra.directchat.MenuPlacementTest
java -cp "$tmp:$cp" com.ferra.directchat.IntroManagementTest
java -cp "$tmp:$cp" com.ferra.directchat.AttachmentOpeningTest
java -cp "$tmp:$cp" com.ferra.directchat.BackgroundDeliveryTest
java -cp "$tmp:$cp" com.ferra.directchat.OutboxPolicyTest
java -cp "$tmp:$cp" com.ferra.directchat.ActivityWireTest
java -cp "$tmp:$cp" com.ferra.directchat.ComposerPolicyTest
java -cp "$tmp:$cp" com.ferra.directchat.BootPolicyTest
java -cp "$tmp:$cp" com.ferra.directchat.DeliveryUiTest
java -cp "$tmp:$cp" com.ferra.directchat.BackupCipherTest
if [ "$#" -eq 1 ]; then java -cp "$tmp:$cp" com.ferra.directchat.TorDaemonHostTest "$1"; fi
