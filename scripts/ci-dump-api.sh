#!/usr/bin/env bash
# TEMP (26.2 port): print signatures of vanilla/Fabric classes Drift touches, as CI annotations.
set -u
mcjar=$(find ~/.gradle/caches .gradle -type f -name 'minecraft-*26.2*.jar' 2>/dev/null | grep -v sources | head -1)
echo "mc jar: $mcjar"
find ~/.gradle/caches .gradle -type f -name '*26.2*.jar' 2>/dev/null | grep -i minecraft | head -20
fapi=$(find ~/.gradle/caches -type f -name 'fabric-screen-api-v1*.jar' | grep -v sources | head -1)
out=api.txt; : > $out
d() { echo "## $1 | $2" >> $out; javap -cp "$mcjar:$fapi" -p "$1" 2>&1 | grep -E "$2" | sed 's/^ *//' >> $out; }
d net.minecraft.client.multiplayer.MultiPlayerGameMode 'handle|Click|Container|interact'
d net.minecraft.client.gui.GuiGraphicsExtractor 'text|enter|String|fill\('
d net.minecraft.client.gui.components.Button 'abstract|Button\(|builder|class'
d net.minecraft.client.gui.components.AbstractButton 'abstract|class'
d net.minecraft.client.gui.screens.Screen 'extract|render|Background'
d net.minecraft.client.player.LocalPlayer 'Message|message'
d net.minecraft.world.entity.player.Player 'Message|message'
d net.minecraft.client.multiplayer.ClientPacketListener 'handleOpenScreen|handleContainer|sendChat|sendCommand'
d net.minecraft.client.player.ClientInput '.'
d net.minecraft.client.player.KeyboardInput '.'
d net.minecraft.world.entity.player.Input 'Input\(|EMPTY'
d net.minecraft.world.inventory.ContainerInput "public static final"
d net.minecraft.client.gui.screens.inventory.AbstractContainerScreen 'leftPos|topPos|imageWidth'
d net.fabricmc.fabric.api.client.screen.v1.ScreenEvents 'static'
unzip -l "$mcjar" | grep -oE 'net/minecraft/world/inventory/[A-Za-z]*(Click|Input)[A-Za-z$]*\.class' >> $out
cat $out
split -l 35 $out apichunk_
for f in $(ls apichunk_* | head -10); do
  msg=$(sed -e 's/%/%25/g' "$f" | awk '{printf "%s%%0A", $0}')
  echo "::warning title=API dump::$msg"
done
