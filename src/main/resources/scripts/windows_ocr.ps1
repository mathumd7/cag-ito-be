param(
    [Parameter(Mandatory=$true)]
    [string]$ImagePath
)

Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskGeneric = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1

Function Await-WinRt($WinRtTask, $ResultType) {
    $asTask = $asTaskGeneric.MakeGenericMethod($ResultType)
    $netTask = $asTask.Invoke($null, @($WinRtTask))
    $netTask.Wait(-1) | Out-Null
    return $netTask.Result
}

try {
    [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime] | Out-Null
    [Windows.Graphics.Imaging.BitmapDecoder, Windows.Graphics.Imaging, ContentType = WindowsRuntime] | Out-Null
    [Windows.Media.Ocr.OcrEngine, Windows.Media.Ocr, ContentType = WindowsRuntime] | Out-Null

    $resolved = (Resolve-Path $ImagePath).Path
    $fileTask = [Windows.Storage.StorageFile]::GetFileFromPathAsync($resolved)
    $file = Await-WinRt $fileTask ([Windows.Storage.StorageFile])

    $streamTask = $file.OpenAsync([Windows.Storage.FileAccessMode]::Read)
    $stream = Await-WinRt $streamTask ([Windows.Storage.Streams.IRandomAccessStream])

    $decoderTask = [Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($stream)
    $decoder = Await-WinRt $decoderTask ([Windows.Graphics.Imaging.BitmapDecoder])

    $bitmapTask = $decoder.GetSoftwareBitmapAsync()
    $bitmap = Await-WinRt $bitmapTask ([Windows.Graphics.Imaging.SoftwareBitmap])

    $engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages()
    if ($null -eq $engine) {
        $engine = [Windows.Media.Ocr.OcrEngine]::TryCreateFromLanguage([Windows.Globalization.Language]::new('en-US'))
    }
    $ocrTask = $engine.RecognizeAsync($bitmap)
    $result = Await-WinRt $ocrTask ([Windows.Media.Ocr.OcrResult])

    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    Write-Output "===OCR_START==="

    $allWords = @()
    if ($result.Lines) {
        foreach ($line in $result.Lines) {
            foreach ($w in $line.Words) {
                if ($null -ne $w.BoundingRect) {
                    $allWords += [PSCustomObject]@{
                        Text = $w.Text
                        X = [double]$w.BoundingRect.X
                        Y = [double]$w.BoundingRect.Y
                        Height = [double]$w.BoundingRect.Height
                        Width = [double]$w.BoundingRect.Width
                    }
                }
            }
        }
    }

    if ($allWords.Count -gt 0) {
        $sorted = $allWords | Sort-Object Y, X
        $currentRow = @()
        $rowMinY = -1.0
        $rowMaxY = -1.0
        $rowAvgH = 0.0

        foreach ($w in $sorted) {
            $wMid = $w.Y + ($w.Height / 2.0)
            if ($currentRow.Count -eq 0) {
                $currentRow += $w
                $rowMinY = $w.Y
                $rowMaxY = $w.Y + $w.Height
                $rowAvgH = $w.Height
            } else {
                $rowMid = ($rowMinY + $rowMaxY) / 2.0
                $lineTolerance = [Math]::Max(10.0, [Math]::Max($rowAvgH, $w.Height) * 0.65)
                $overlap = [Math]::Min($rowMaxY, ($w.Y + $w.Height)) - [Math]::Max($rowMinY, $w.Y)
                if ($overlap -gt ($w.Height * 0.3) -or [Math]::Abs($wMid - $rowMid) -le $lineTolerance) {
                    $currentRow += $w
                    $rowMinY = [Math]::Min($rowMinY, $w.Y)
                    $rowMaxY = [Math]::Max($rowMaxY, ($w.Y + $w.Height))
                    $rowAvgH = ($currentRow | Measure-Object -Property Height -Average).Average
                } else {
                    $rowText = ($currentRow | Sort-Object X | ForEach-Object { $_.Text }) -join ' '
                    Write-Output $rowText
                    $currentRow = @($w)
                    $rowMinY = $w.Y
                    $rowMaxY = $w.Y + $w.Height
                    $rowAvgH = $w.Height
                }
            }
        }
        if ($currentRow.Count -gt 0) {
            $rowText = ($currentRow | Sort-Object X | ForEach-Object { $_.Text }) -join ' '
            Write-Output $rowText
        }
    } elseif ($result.Lines) {
        foreach ($line in $result.Lines) {
            Write-Output $line.Text
        }
    } else {
        Write-Output $result.Text
    }

    Write-Output "===OCR_END==="
} catch {
    Write-Error $_.Exception.Message
    exit 1
}
