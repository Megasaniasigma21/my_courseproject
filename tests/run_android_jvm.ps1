$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$cache = Join-Path $env:USERPROFILE '.gradle\caches\modules-2\files-2.1'
$kotlinHome = 'C:\Program Files\Android\Android Studio\plugins\Kotlin\kotlinc'
$java = 'C:\Program Files\Android\Android Studio\jbr\bin\java.exe'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$android = Get-ChildItem 'C:\androidstudio\platforms' -Recurse -Filter android.jar | Select-Object -First 1 -ExpandProperty FullName
function Find-Jar($pattern) {
    $jar = Get-ChildItem $cache -Recurse -Filter $pattern -File | Where-Object { $_.Name -notmatch 'sources|javadoc' } | Select-Object -First 1 -ExpandProperty FullName
    if (-not $jar) { throw "Dependency not found: $pattern" }
    return $jar
}
$jars = @(Find-Jar 'junit-4.13.2.jar'; Find-Jar 'hamcrest-core-1.3.jar'; Find-Jar 'retrofit-*.jar'; Find-Jar 'gson-*.jar'; Find-Jar 'okhttp-*.jar')
$cp = (@($android) + $jars) -join ';'
$out = Join-Path $project 'tests\android-jvm-tests.jar'
$sources = @(
    "$project\app\src\main\java\com\example\courseproject\CatalogSearch.kt",
    "$project\app\src\main\java\com\example\courseproject\Film.kt",
    "$project\app\src\test\java\com\example\courseproject\CatalogSearchTest.kt",
    "$PSScriptRoot\android\PlanFilmTest.kt",
    "$PSScriptRoot\android-support\AccountsStub.kt"
)
& $java "-Dkotlin.home=$kotlinHome" -cp "$kotlinHome\lib\*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler @sources -cp $cp -d $out
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -cp "$out;$cp;$kotlinHome\lib\kotlin-stdlib.jar" org.junit.runner.JUnitCore com.example.courseproject.CatalogSearchTest com.example.courseproject.PlanFilmTest
exit $LASTEXITCODE
