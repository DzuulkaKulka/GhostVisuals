$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$ProgressPreference = 'SilentlyContinue'

Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
namespace ZoomAudio {
  [Guid("C02216F6-8C67-4B5B-9D00-D008E73E0064"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  public interface IAudioMeterInformation { int GetPeakValue(out float peak); }
  [Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  public interface IMMDevice {
    int Activate(ref Guid iid, int clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object iface);
  }
  [Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  public interface IMMDeviceEnumerator {
    int EnumAudioEndpoints(int dataFlow, int stateMask, out IntPtr devices);
    int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice device);
  }
  [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] public class MMDeviceEnumerator { }
  public static class Cmd {
    static System.Collections.Concurrent.ConcurrentQueue<string> q = new System.Collections.Concurrent.ConcurrentQueue<string>();
    static volatile bool eof;
    static readonly System.Threading.AutoResetEvent wake = new System.Threading.AutoResetEvent(false);
    public static void Wait() { if (q.IsEmpty) wake.WaitOne(60); }
    public static void Start() {
      var t = new System.Threading.Thread(() => {
        string l;
        while ((l = Console.In.ReadLine()) != null) { q.Enqueue(l); wake.Set(); }
        eof = true;
      });
      t.IsBackground = true;
      t.Start();
    }
    public static string Poll() { string l; return q.TryDequeue(out l) ? l : null; }
    public static bool Eof { get { return eof && q.IsEmpty; } }
  }
  public static class Meter {
    static IAudioMeterInformation meter;
    public static float Peak() {
      try {
        if (meter == null) {
          var en = (IMMDeviceEnumerator)(new MMDeviceEnumerator());
          IMMDevice dev;
          en.GetDefaultAudioEndpoint(0, 1, out dev);
          Guid iid = typeof(IAudioMeterInformation).GUID;
          object o;
          dev.Activate(ref iid, 23, IntPtr.Zero, out o);
          meter = (IAudioMeterInformation)o;
        }
        float p; meter.GetPeakValue(out p); return p;
      } catch { meter = null; return 0f; }
    }
  }
}
"@

Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
  $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
  $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
  $null = $t.Wait(4000)
  if ($t.IsCompleted) { $t.Result }
}
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamReference, Windows.Storage.Streams, ContentType=WindowsRuntime]
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])

$asStream = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [type[]]@([Windows.Storage.Streams.IInputStream]))
function B64([string]$s) { [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($s)) }

$lastKey = ''
$thumbOk = $false
$retry = 0
[ZoomAudio.Cmd]::Start()
$tick = 0
while ($true) {
  # commands from the game: prev / toggle / next / quit
  $cmd = [ZoomAudio.Cmd]::Poll()
  if ($cmd) {
    $c = $cmd.Trim()
    if ($c -eq 'quit') { break }
    $s = $mgr.GetCurrentSession()
    if ($s) {
      switch ($c) {
        'prev'   { $null = $s.TrySkipPreviousAsync() }
        'toggle' { $null = $s.TryTogglePlayPauseAsync() }
        'next'   { $null = $s.TrySkipNextAsync() }
      }
    }
  }
  if ([ZoomAudio.Cmd]::Eof) { break }

  [Console]::Out.WriteLine('L|' + [ZoomAudio.Meter]::Peak().ToString([Globalization.CultureInfo]::InvariantCulture))

  if ($s) {
    $fastStatus = [string]$s.GetPlaybackInfo().PlaybackStatus
    if ($fastStatus -ne $status) {
      $status = $fastStatus
      [Console]::Out.WriteLine('S|' + $status)
    }
  }
  if ($tick % 5 -eq 0) {
    $s = $mgr.GetCurrentSession()
    if ($s) {
      $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
      $status = [string]$s.GetPlaybackInfo().PlaybackStatus
      if ($props) {
        $key = $props.Title + '|' + $props.Artist
        [Console]::Out.WriteLine('M|' + (B64 $props.Title) + '|' + (B64 $props.Artist) + '|' + $status)
        $tl = $s.GetTimelineProperties()
        if ($tl) {
          $pos = $tl.Position.TotalSeconds
          if ($status -eq 'Playing' -and $tl.LastUpdatedTime.Year -gt 2000) {
            $pos += ([DateTimeOffset]::UtcNow - $tl.LastUpdatedTime).TotalSeconds
          }
          [Console]::Out.WriteLine([string]::Format([Globalization.CultureInfo]::InvariantCulture, 'P|{0:0.000}|{1:0.0}', $pos, $tl.EndTime.TotalSeconds))
        }
        if ($key -ne $lastKey) { $lastKey = $key; $thumbOk = $false; $retry = 0 }
        if (-not $thumbOk -and $retry -lt 10) {
          $retry++
          try {
            $thumb = $props.Thumbnail
            if ($thumb) {
              $stream = Await ($thumb.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
              if ($stream) {
                $net = $asStream.Invoke($null, @($stream))
                $ms = New-Object System.IO.MemoryStream
                $net.CopyTo($ms)
                if ($ms.Length -gt 0) {
                  [Console]::Out.WriteLine('T|' + [Convert]::ToBase64String($ms.ToArray()))
                  $thumbOk = $true
                }
                $stream.Dispose()
              }
            }
          } catch { }
        }
      }
    } else {
      $lastKey = ''
      [Console]::Out.WriteLine('N|')
    }
  }
  $tick++
  [Console]::Out.Flush()
  [ZoomAudio.Cmd]::Wait()
}
