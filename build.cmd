@echo off
setlocal
chcp 65001 >nul
pushd "%~dp0"
set "LIB=%SystemRoot%\Microsoft.NET\Framework64\v4.0.30319"
"%LIB%\csc.exe" /target:winexe /out:TieZhu.exe /nologo /optimize+ /platform:x64 /codepage:65001 /r:WPF\WindowsBase.dll /r:WPF\PresentationCore.dll /r:WPF\PresentationFramework.dll /r:System.Xaml.dll /r:System.Web.Extensions.dll /r:System.IO.Compression.dll /r:System.IO.Compression.FileSystem.dll /win32icon:zhu.ico /r:System.Drawing.dll /resource:Window.xaml,Window.xaml /resource:祝宝\pod.png,pod.png /resource:祝宝\jump0.png,jump0.png /resource:祝宝\jump1.png,jump1.png /resource:祝宝\jump2.png,jump2.png /resource:祝宝\jump3.png,jump3.png /resource:祝宝\jump4.png,jump4.png /resource:祝宝\jump5.png,jump5.png /resource:祝宝\jump6.png,jump6.png /resource:祝宝\jump7.png,jump7.png /resource:祝宝\jump8.png,jump8.png /resource:祝宝\jump9.png,jump9.png /resource:祝宝\jump10.png,jump10.png /resource:祝宝\jump11.png,jump11.png /resource:catalog.tsv,catalog.tsv /resource:祝宝\pig.png,pig.png /resource:Reactions.tsv,Reactions.tsv /resource:Noto-Emoji-LICENSE.txt,Noto-Emoji-LICENSE.txt TieZhu.cs Components.cs QQ.cs Reactions.cs
set rc=%errorlevel%
popd
exit /b %rc%