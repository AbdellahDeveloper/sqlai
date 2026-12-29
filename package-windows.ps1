param([string]$Destination = "target/windows")

$ErrorActionPreference = "Stop"
Push-Location $PSScriptRoot
try {
    $target = Join-Path $PSScriptRoot "target"
    $staging = Join-Path $target "package-$([guid]::NewGuid())"
    $modules = New-Item -ItemType Directory -Path "$staging/modules" -Force
    mvn -B package dependency:copy-dependencies "-DincludeScope=runtime" "-DoutputDirectory=$staging"
    if ($LASTEXITCODE) { throw "Maven build failed" }

    $project = ([xml](Get-Content pom.xml -Raw)).project
    $jar = Get-Item "target/$($project.artifactId)-$($project.version).jar"
    Copy-Item -LiteralPath $jar.FullName -Destination $staging
    Get-ChildItem $staging -File | Where-Object Name -Match '^(javafx-|jdk-jsobject-)' |
        Move-Item -Destination $modules.FullName

    jpackage --type app-image --name SQLAI --dest $Destination --input $staging `
        --icon src/main/resources/icons/sqlai.ico --main-jar $jar.Name `
        --main-class com.sqlai.SqlAiApplication `
        --java-options '--module-path=$APPDIR/modules' `
        --java-options '--add-modules=javafx.controls,javafx.fxml,javafx.web' `
        --java-options '--enable-native-access=javafx.graphics,javafx.media,javafx.web,ALL-UNNAMED'
    if ($LASTEXITCODE) { throw "Windows packaging failed" }
    $folder = (Resolve-Path -LiteralPath $Destination).Path
    [IO.Compression.ZipFile]::CreateFromDirectory(
        "$folder/SQLAI", "$folder/SQLAI-windows-x64.zip",
        [IO.Compression.CompressionLevel]::Optimal, $true)
} finally {
    Pop-Location
    if ($modules -and (Resolve-Path -LiteralPath $staging).Path -eq $staging -and
        (Split-Path -Parent $staging) -eq $target) {
        Remove-Item -LiteralPath $staging -Recurse -Force
    }
}
