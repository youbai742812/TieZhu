@echo off
setlocal
start "" "%~dp0runtime\pythonw.exe" -B -X utf8 "%~dp0run.pyw" --choose
