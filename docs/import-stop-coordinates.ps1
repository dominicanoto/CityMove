$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$patterns=@(Get-Content (Join-Path $root 'android/app/src/main/assets/patterns.json') -Raw -Encoding utf8 | ConvertFrom-Json | Where-Object {$_.type -ne 'metro'})
$results=@($patterns | ForEach-Object -Parallel {
 $p=$_
 try {
  $h=(Invoke-WebRequest -Uri $p.source -UseBasicParsing -TimeoutSec 25).Content
  $lists=@(foreach($ol in [regex]::Matches($h,'<ol class="route-page__stops-list">([\s\S]*?)</ol>')){
   $stops=@(foreach($li in [regex]::Matches($ol.Groups[1].Value,'<li\b[^>]*>[\s\S]*?</li>')){
    $a=[regex]::Match($li.Value,'<a\b[^>]*href="([^"]+)"[^>]*lang="uk"[^>]*>([\s\S]*?)</a>')
    if(!$a.Success){continue}
    $url=[System.Net.WebUtility]::HtmlDecode($a.Groups[1].Value)
    $lat=[regex]::Match($url,'[?&]lat=([-.\d]+)');$lng=[regex]::Match($url,'[?&]lng=([-.\d]+)')
    if(!$lat.Success -or !$lng.Success){continue}
    $name=[System.Net.WebUtility]::HtmlDecode(($a.Groups[2].Value -replace '<[^>]+>','').Trim())
    @{name=$name;lat=[double]$lat.Groups[1].Value;lng=[double]$lng.Groups[1].Value}
   })
   if($stops.Count -gt 2){ ,$stops }
  })
  @{type=$p.type;number=$p.number;source=$p.source;directions=$lists}
 }catch{ @{type=$p.type;number=$p.number;source=$p.source;directions=@();error=$_.Exception.Message} }
} -ThrottleLimit 4)
$json=ConvertTo-Json -InputObject $results -Depth 20 -Compress
[IO.File]::WriteAllText((Join-Path $root 'data/ground-stop-coordinates.json'),$json,[Text.UTF8Encoding]::new($false))
"Routes with coordinates: $(@($results | Where-Object {$_.directions.Count -gt 0}).Count) / $($results.Count)"

