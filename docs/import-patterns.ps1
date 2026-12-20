param([string]$Root)
$routes=Get-Content -Raw -Encoding UTF8 "$Root/android/app/src/main/assets/routes.json" | ConvertFrom-Json
$results=$routes | Where-Object { $_.type -in @('tram','trolleybus','bus') } | ForEach-Object -Parallel {
 $r=$_
 try {
  $url="https://gt.kh.ua/uk/$($r.type)/$($r.number)"
  $response=Invoke-WebRequest -Uri $url -TimeoutSec 20 -ErrorAction Stop
  $html=$response.Content
  $lists=[regex]::Matches($html,'<ol class="route-page__stops-list">([\s\S]*?)</ol>')
  $directions=@(foreach($list in $lists) {
   $names=@([regex]::Matches($list.Groups[1].Value,'<a\b[^>]*\blang="uk"[^>]*>([\s\S]*?)</a>') | ForEach-Object { [System.Net.WebUtility]::HtmlDecode(($_.Groups[1].Value -replace '<[^>]+>','').Trim()) })
   if($names.Count -gt 1) { ,$names }
  })
  if($directions.Count -gt 0) { [pscustomobject]@{type=$r.type;number=$r.number;source=$url;directions=$directions} }
 } catch {}
} -ThrottleLimit 8
$results=@($results | Sort-Object type,number)
$json=ConvertTo-Json -InputObject $results -Depth 12 -Compress
[IO.File]::WriteAllText("$Root/android/app/src/main/assets/patterns.json",$json,[Text.UTF8Encoding]::new($false))
Write-Output "Imported $($results.Count) route patterns"
$results | Where-Object { $_.type -eq 'trolleybus' -and $_.number -eq '1' } | ConvertTo-Json -Depth 8
