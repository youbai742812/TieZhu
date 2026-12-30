from pathlib import Path
import ctypes
import runpy
import sys
base=Path(__file__).resolve().parent
sys.path.insert(0,str(base))
try:
    runpy.run_path(str(base/"贴祝.pyw"), run_name="__main__")
except Exception as ex:
    ctypes.windll.user32.MessageBoxW(None,"请完整解压后再运行。\n"+str(ex),"贴祝未启动",16)
