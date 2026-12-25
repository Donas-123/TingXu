$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$j='C:/Program Files/Java/jdk-17/bin'
$b='sdk/android-15'
$a='sdk/android-35/android.jar'
$s='app/src/main'
[xml]$manifest = Get-Content -Raw -LiteralPath "$s/AndroidManifest.xml"
$version = $manifest.DocumentElement.GetAttribute('versionName','http://schemas.android.com/apk/res/android')
if ($version -notmatch '^[0-9][0-9A-Za-z._-]*$') { throw 'Invalid versionName' }
$apk = "TingXu-v$version.apk"
$o='out/'+[guid]::NewGuid().ToString('N')
New-Item -ItemType Directory "$o/classes","$o/test" | Out-Null
& "$j/javac.exe" -encoding UTF-8 -d "$o/test" "$s/java/local/loop/Sequence.java" "$s/java/local/loop/Order.java" "$s/java/local/loop/PlaybackTime.java" "$s/java/local/loop/TrackName.java" "$s/java/local/loop/Subtitles.java" "$s/java/local/loop/LegacyCheck.java" "$s/java/local/loop/FolderPlan.java" "$s/java/local/loop/PlaylistName.java" tests/SequenceTest.java
& "$j/java.exe" -cp "$o/test" local.loop.SequenceTest
& "$b/aapt2.exe" compile --dir "$s/res" -o "$o/res.zip"
& "$b/aapt2.exe" link -I $a --manifest "$s/AndroidManifest.xml" -o "$o/base.apk" "$o/res.zip"
$src=(Get-ChildItem "$s/java/local/loop/*.java").FullName
& "$j/javac.exe" -encoding UTF-8 --release 8 -cp $a -d "$o/classes" $src
& "$j/jar.exe" cf "$o/app.jar" -C "$o/classes" .
& "$j/java.exe" -cp "$b/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $a --output $o "$o/app.jar"
& "$j/jar.exe" uf "$o/base.apk" -C $o classes.dex
& "$b/zipalign.exe" -f 4 "$o/base.apk" "$o/aligned.apk"
if (!(Test-Path local.p12)) {
  $env:LOOP_PASS=[guid]::NewGuid().ToString('N')
  Set-Content local.pass $env:LOOP_PASS -Encoding ascii
  & "$j/keytool.exe" -genkeypair -keystore local.p12 -storepass:env LOOP_PASS -alias loop -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Loop
}
& "$j/java.exe" -jar "$b/lib/apksigner.jar" sign --ks local.p12 --ks-pass file:local.pass --out $apk "$o/aligned.apk"
& "$j/java.exe" -jar "$b/lib/apksigner.jar" verify --verbose $apk
