Add-Type -AssemblyName System.Drawing
$src = "C:\Users\davit\Desktop\Kurumi\Gemini_Generated_Image_2oj10n2oj10n2oj1.jpg"
$out = "C:\Users\davit\AppData\Local\Temp\claude\C--Users-davit--claude-spares-spare-h9fuLP\6df88a3c-5774-4c7b-887a-28b6171f29f5\scratchpad\icons"
New-Item -ItemType Directory -Force $out | Out-Null
$names = @(
 'home','library','folder','settings_cog','arrow_left','chevron_right',
 'play','pause','forward','undo','redo','badge_captions',
 'speed_fast','picture_in_picture','search','close','plus','sort_vertical',
 'reload','cloud','trash','logout','circle_info','star',
 'video','tv','check','user','headphone','sun')
# row icon regions in source pixels: top, bottom (just above each row's labels)
$rows = @(@(0,322), @(432,727), @(800,1156), @(1275,1600), @(1665,1988))
$img = New-Object System.Drawing.Bitmap $src
$cw = $img.Width / 6.0
$size = 128
for ($i = 0; $i -lt 30; $i++) {
  $r = [math]::Floor($i / 6); $c = $i % 6
  $x0 = [int][math]::Round($c * $cw); $x1 = [int][math]::Round(($c + 1) * $cw)
  $y0 = $rows[$r][0]; $y1 = $rows[$r][1]
  $w = $x1 - $x0; $h = $y1 - $y0
  $cell = New-Object System.Drawing.Bitmap $w, $h, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
  $minX = $w; $minY = $h; $maxX = -1; $maxY = -1
  for ($y = 0; $y -lt $h; $y++) {
    for ($x = 0; $x -lt $w; $x++) {
      $p = $img.GetPixel($x0 + $x, $y0 + $y)
      $gd = [math]::Min($p.G - $p.R, $p.G - $p.B)
      if ($gd -ge 110) { $a = 0 }
      elseif ($gd -le 30) { $a = 255 }
      else { $a = [int](255 * (110 - $gd) / 80.0) }
      if ($a -gt 0) {
        $g = [math]::Min($p.G, [math]::Max($p.R, $p.B))
        $cell.SetPixel($x, $y, [System.Drawing.Color]::FromArgb($a, $p.R, $g, $p.B))
        if ($a -gt 40) {
          if ($x -lt $minX) { $minX = $x }; if ($x -gt $maxX) { $maxX = $x }
          if ($y -lt $minY) { $minY = $y }; if ($y -gt $maxY) { $maxY = $y }
        }
      }
    }
  }
  $bw = $maxX - $minX + 1; $bh = $maxY - $minY + 1
  $side = [math]::Max($bw, $bh); $pad = [int]($side * 0.06)
  $canvas = $side + 2 * $pad
  $dst = New-Object System.Drawing.Bitmap $size, $size, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
  $g2 = [System.Drawing.Graphics]::FromImage($dst)
  $g2.Clear([System.Drawing.Color]::Transparent)
  $g2.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
  $g2.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
  $scale = $size / [double]$canvas
  $dx = (($canvas - $bw) / 2.0) * $scale; $dy = (($canvas - $bh) / 2.0) * $scale
  $destRect = New-Object System.Drawing.RectangleF($dx, $dy, ($bw * $scale), ($bh * $scale))
  $srcRect = New-Object System.Drawing.RectangleF($minX, $minY, $bw, $bh)
  $g2.DrawImage($cell, $destRect, $srcRect, [System.Drawing.GraphicsUnit]::Pixel)
  $g2.Dispose()
  $dst.Save("$out\px_$($names[$i]).png", [System.Drawing.Imaging.ImageFormat]::Png)
  $dst.Dispose(); $cell.Dispose()
}
$img.Dispose()
# contact sheet on dark violet for review
$sheet = New-Object System.Drawing.Bitmap (6 * 140), (5 * 140)
$gs = [System.Drawing.Graphics]::FromImage($sheet)
$gs.Clear([System.Drawing.Color]::FromArgb(14, 9, 24))
for ($i = 0; $i -lt 30; $i++) {
  $t = [System.Drawing.Image]::FromFile("$out\px_$($names[$i]).png")
  $gs.DrawImage($t, ($i % 6) * 140 + 6, [math]::Floor($i / 6) * 140 + 6, 128, 128)
  $t.Dispose()
}
$sheet.Save("$out\_sheet.png", [System.Drawing.Imaging.ImageFormat]::Png)
"done"
