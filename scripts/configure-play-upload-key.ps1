# Run on the trusted Windows PC that will retain the upload key.
# Requires Java keytool and an authenticated GitHub CLI with repository administration rights.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$Repo = 'jswizzle3737/Prompt-Andriod-app-'
$Alias = 'promptoptimizer-upload'
$Directory = Join-Path $env:LOCALAPPDATA 'PromptOptimizer\play-signing'
$Keystore = Join-Path $Directory 'promptoptimizer-upload.p12'
$ProtectedPassword = Join-Path $Directory 'upload-password.dpapi'
$Certificate = Join-Path $Directory 'promptoptimizer-upload-cert.pem'
$SecretNames = @('RELEASE_KEYSTORE_BASE64', 'RELEASE_KEYSTORE_PASSWORD', 'RELEASE_KEY_ALIAS', 'RELEASE_KEY_PASSWORD')

$Gh = Get-Command gh -ErrorAction Stop
$Keytool = (Get-Command keytool -ErrorAction SilentlyContinue).Source
if (-not $Keytool) {
    $Keytool = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr\bin\keytool.exe'
    if (-not (Test-Path -LiteralPath $Keytool)) { throw 'Install Java 21 or Android Studio first.' }
}

# Do not overwrite a configured signing identity or secrets.
& $Gh.Source auth status
if ($LASTEXITCODE -ne 0) { throw 'Run gh auth login first.' }
$Existing = & $Gh.Source secret list --repo $Repo --json name --jq '.[].name'
if ($LASTEXITCODE -ne 0) { throw 'Unable to inspect repository secret names; no key was created.' }
if (@($Existing | Where-Object { $_ -in $SecretNames }).Count -gt 0) {
    throw 'One or more signing secrets already exist. Do not overwrite them until the upload certificate is reconciled.'
}
if ((Test-Path -LiteralPath $Keystore) -or (Test-Path -LiteralPath $ProtectedPassword)) {
    throw "Existing local key material found at $Directory. Do not generate a replacement."
}
New-Item -ItemType Directory -Path $Directory -Force | Out-Null

# SecureString encryption without an explicit key uses Windows DPAPI for the current user.
$Bytes = New-Object byte[] 32
$Rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try { $Rng.GetBytes($Bytes) } finally { $Rng.Dispose() }
$Password = [Convert]::ToBase64String($Bytes)
[Array]::Clear($Bytes, 0, $Bytes.Length)
$Secure = ConvertTo-SecureString $Password -AsPlainText -Force
$Secure | ConvertFrom-SecureString | Set-Content -LiteralPath $ProtectedPassword
$env:PROMPTOPTIMIZER_SIGNING_PASSWORD = $Password

function Set-RepositorySecret([string]$Name, [string]$Value) {
    $Info = New-Object System.Diagnostics.ProcessStartInfo
    $Info.FileName = $Gh.Source
    $Info.Arguments = "secret set $Name --repo $Repo"
    $Info.UseShellExecute = $false
    $Info.RedirectStandardInput = $true
    # Avoid exposing secret values in command arguments or terminal output.
    $Process = [Diagnostics.Process]::Start($Info)
    try {
        $Process.StandardInput.Write($Value)
        $Process.StandardInput.Close()
        $Process.WaitForExit()
        if ($Process.ExitCode -ne 0) { throw "Unable to set $Name. Retain the local upload key and do not regenerate it." }
    } finally { $Process.Dispose() }
}

try {
    & $Keytool -genkeypair -keystore $Keystore -storetype PKCS12 -keyalg RSA -keysize 2048 `
        -validity 10000 -alias $Alias -dname 'CN=PromptOptimizer Upload,O=PromptOptimizer' `
        '-storepass:env' PROMPTOPTIMIZER_SIGNING_PASSWORD '-keypass:env' PROMPTOPTIMIZER_SIGNING_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'Key generation failed; inspect local state before retrying.' }
    & $Keytool -exportcert -rfc -keystore $Keystore -alias $Alias `
        '-storepass:env' PROMPTOPTIMIZER_SIGNING_PASSWORD -file $Certificate
    if ($LASTEXITCODE -ne 0) { throw 'Public certificate export failed.' }
    Set-RepositorySecret 'RELEASE_KEYSTORE_BASE64' ([Convert]::ToBase64String([IO.File]::ReadAllBytes($Keystore)))
    Set-RepositorySecret 'RELEASE_KEYSTORE_PASSWORD' $Password
    Set-RepositorySecret 'RELEASE_KEY_ALIAS' $Alias
    Set-RepositorySecret 'RELEASE_KEY_PASSWORD' $Password
    & $Keytool -printcert -file $Certificate
    if ($LASTEXITCODE -ne 0) { throw 'Public certificate fingerprint could not be read.' }
    Write-Host "Upload key retained at $Directory; repository signing secrets configured."
    Write-Host 'Back up the encrypted keystore and its password separately in your password manager or secure storage. DPAPI backup alone is not portable to other Windows users/devices.'
    Write-Host 'Only the public PEM certificate may be shared for certificate registration. Never upload the private keystore to a repository.'
} finally {
    Remove-Item Env:PROMPTOPTIMIZER_SIGNING_PASSWORD -ErrorAction SilentlyContinue
    $Password = $null
    $Secure.Dispose()
}
