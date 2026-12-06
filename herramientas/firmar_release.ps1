# Ejecutar en la raíz del proyecto desde PowerShell. No registra contraseñas en Git.
$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
Set-Location $raiz
if (-not $env:MULTITIENDA_SIGN_STORE) { $env:MULTITIENDA_SIGN_STORE = Join-Path $HOME 'multitienda-entrega.jks' }
if (-not $env:MULTITIENDA_SIGN_ALIAS) { $env:MULTITIENDA_SIGN_ALIAS = 'multitienda' }
if (-not (Test-Path $env:MULTITIENDA_SIGN_STORE)) {
    & keytool -genkeypair -storetype JKS -keystore $env:MULTITIENDA_SIGN_STORE -alias $env:MULTITIENDA_SIGN_ALIAS -keyalg RSA -keysize 3072 -validity 10000
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la clave de firma.' }
}
function Leer-Secreto($mensaje) {
    $secure = Read-Host $mensaje -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}
try {
    $env:MULTITIENDA_SIGN_STORE_PASSWORD = Leer-Secreto 'Contraseña del JKS'
    $env:MULTITIENDA_SIGN_KEY_PASSWORD = Leer-Secreto 'Contraseña de la clave (si es la misma, repetir)'
    $url = Read-Host 'URL HTTPS del backend actualizado (Enter = Render original)'
    if ([string]::IsNullOrWhiteSpace($url)) { $url = 'https://appmultitienda.onrender.com/' }
    if ($url -notmatch '^https://[^\s]+/$') { throw 'Introduce una URL HTTPS terminada en /.' }
    $reportes = Read-Host 'URL HTTPS de reportes opcional (Enter = backend original)'
    if ($reportes -and $reportes -notmatch '^https://[^\s]+/$') { throw 'Introduce una URL HTTPS terminada en /.' }
    & .\gradlew.bat :app:assembleRelease --no-configuration-cache "-PMULTITIENDA_API_URL=$url" "-PMULTITIENDA_REPORTES_URL=$reportes"
    if ($LASTEXITCODE -ne 0) { throw 'Falló la compilación release.' }
    $apk = Join-Path $raiz 'app\build\outputs\apk\release\app-release.apk'
    if (-not (Test-Path $apk)) { throw 'No se encontró el APK firmado esperado.' }
    Write-Host "APK generado: $apk. Verifica con apksigner verify --verbose --print-certs antes de entregar."
} finally {
    Remove-Item Env:MULTITIENDA_SIGN_STORE_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:MULTITIENDA_SIGN_KEY_PASSWORD -ErrorAction SilentlyContinue
}
