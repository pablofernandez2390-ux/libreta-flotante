// Lo ejecuta Capacitor solo, al sincronizar. Declara el globo flotante y las entradas "Guardar en Libreta".
const fs = require('fs'), path = require('path');
const p = path.join(__dirname, '..', 'android', 'app', 'src', 'main', 'AndroidManifest.xml');
const cambiar = (s, a, b) => { if (!s.includes(a)) throw new Error('No encontré: ' + a); return s.replace(a, b); };
if (fs.existsSync(p)) {
  let s = fs.readFileSync(p, 'utf8');
  if (!s.includes('GloboServicio')) {
    s = cambiar(s, '</application>', `
        <service android:name=".GloboServicio" android:exported="false" android:foregroundServiceType="specialUse">
            <property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="Globo flotante para abrir las notas sobre otras apps, activado por la persona" />
        </service>
        <receiver android:name=".Arranque" android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>
        <activity android:name=".GuardarActivity" android:exported="true" android:label="Guardar en Libreta" android:theme="@android:style/Theme.NoDisplay"
            android:excludeFromRecents="true" android:noHistory="true" android:taskAffinity="">
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
                <data android:mimeType="image/*" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.PROCESS_TEXT" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        </activity>
    </application>`);
    s = cambiar(s, '</manifest>', `
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
</manifest>`);
    s = cambiar(s, 'android:allowBackup="true"', 'android:allowBackup="false"');   // las notas no salen del teléfono solas
    fs.writeFileSync(p, s);
    console.log('Manifiesto: globo flotante y Guardar en Libreta');
  }
}
