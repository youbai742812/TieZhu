"""贴祝  ·  窗口与交互。演示、测试和实际使用共用界面。"""
from concurrent.futures import ThreadPoolExecutor
import datetime
import json
import math
import os
from pathlib import Path
import re
from threading import Event
import time
import unicodedata

from PySide6.QtWidgets import (
    QApplication, QMainWindow, QWidget, QFrame, QVBoxLayout, QHBoxLayout, QLabel,
    QLineEdit, QPushButton, QScrollArea, QStackedWidget, QMenu, QDialog, QSizePolicy,
    QCheckBox, QAbstractButton, QMessageBox, QToolTip, QPlainTextEdit
)
from PySide6.QtGui import (
    QIcon, QPainter, QPixmap, QColor, QBrush, QFont, QFontMetrics, QPainterPath,
    QPen, QLinearGradient, QRadialGradient, QShortcut, QKeySequence, QCursor
)
from PySide6.QtCore import Qt, QTimer, QEvent, QPointF, QRectF, QSize
import qq_reaction as qq

ART = Path(__file__).resolve().parent / '祝宝'
BLUE='#145aff'
INK='#101c36'
MUTE='#61718b'
AC=Qt.AlignmentFlag.AlignCenter
L=Qt.AlignmentFlag.AlignLeft | Qt.AlignmentFlag.AlignVCenter
R=Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter
PTR=Qt.CursorShape.PointingHandCursor
NO=Qt.PenStyle.NoPen
C=QColor
FM='Microsoft YaHei UI'


def search_text(text):
    return unicodedata.normalize("NFKC",str(text)).casefold().replace("\ufe0f","").replace("\ufe0e","")


def font(px,weight=400,face=FM):
    f=QFont(face)
    f.setPixelSize(px)
    f.setWeight(QFont.Weight(weight))
    f.setHintingPreference(QFont.HintingPreference.PreferNoHinting)
    return f


def box(w,vert=True,m=(0,0,0,0),sp=0):
    lay=(QVBoxLayout if vert else QHBoxLayout)(w)
    lay.setContentsMargins(*m)
    lay.setSpacing(sp)
    return lay


def label(t='',px=14,col=INK,weight=400):
    el=QLabel(t)
    el.setFont(font(px,weight))
    el.setTextFormat(Qt.TextFormat.PlainText)
    el.setStyleSheet('color:'+col+';background:transparent;')
    return el


def pen(col,width=1.7):
    return QPen(C(col),width,Qt.PenStyle.SolidLine,Qt.PenCapStyle.RoundCap,Qt.PenJoinStyle.RoundJoin)


def symbol(kind,col=BLUE):
    pm=QPixmap(72,72)
    pm.fill(Qt.transparent)
    p=QPainter(pm)
    p.setRenderHint(QPainter.Antialiasing)
    p.scale(3,3)
    p.setPen(pen(col))
    if kind in ('star','pin'):
        a=QPainterPath()
        for j in range(10):
            r=9.9 if j%2==0 else 5.15
            t=j*math.pi/5
            (a.moveTo if j==0 else a.lineTo)(12+r*math.sin(t),12-r*math.cos(t))
        a.closeSubpath()
        if kind=='pin':p.setBrush(C(col))
        p.drawPath(a)
    elif kind=='refresh':
        p.drawArc(QRectF(4,4,16,16),35*16,292*16)
        p.drawLine(15,8,20,8);p.drawLine(20,3,20,8)
    elif kind=='next':
        p.drawLine(4,12,20,12);p.drawLine(14,6,20,12);p.drawLine(14,18,20,12)
    elif kind=='search':
        p.drawEllipse(QRectF(4,3.5,13,13));p.drawLine(15,15,21,21)
    elif kind=='plus':
        p.drawLine(5,12,19,12);p.drawLine(12,5,12,19)
    elif kind=='undo':
        p.drawLine(4,10,10,4);p.drawLine(4,10,10,16);p.drawLine(4,10,14,10)
        p.drawArc(QRectF(8,10,12,12),90*16,-100*16)
    elif kind=='power':
        p.drawLine(12,3,12,11);p.drawArc(QRectF(4,5,16,16),124*16,292*16)
    elif kind=='more':
        p.setBrush(C(col));p.setPen(NO)
        for x in (5,12,19):p.drawEllipse(QPointF(x,12),1.6,1.6)
    elif kind=='close':
        p.drawLine(6,6,18,18);p.drawLine(6,18,18,6)
    p.end()
    pm.setDevicePixelRatio(3)
    return QIcon(pm)


def button(text,fn,kind='soft',icon=None,height=36,tip=None):
    b=QPushButton(text)
    b.setObjectName(kind)
    b.setFixedHeight(height);b.setCursor(PTR)
    b.setFont(font(14,600));b.setAutoDefault(False)
    b.clicked.connect(lambda _=False:fn())
    if icon:
        b.setIcon(symbol(icon,'white' if kind=='primary' else BLUE if kind!='quiet' else MUTE))
        b.setIconSize(QSize(19,19))
    if tip:b.setToolTip(tip)
    return b


def field(hint,h=42):
    f=QLineEdit()
    f.setFixedHeight(h)
    f.setFont(font(15))
    f.setClearButtonEnabled(True)
    f.setPlaceholderText(hint)
    return f


CSS="""
QWidget {color:#101c36;}
QWidget#board, QDialog {background:#ffffff;border-radius:22px;}
QMenu {background:white; border:1px solid #d9e3f4; padding:5px;font:14px "Microsoft YaHei UI";}
QMenu::item {padding:8px 19px;border-radius:6px;}
QMenu::item:selected {background:#eaf2ff;}
QToolTip {background:#132846;color:white;border:0; padding:6px;}
QPushButton {border:0;border-radius:11px; padding:0px 13px;}
QPushButton#primary {color:white;background:qlineargradient(x1:0,y1:0,x2:0.2,y2:1,stop:0 #458dff,stop:.56 #1a61fa,stop:1 #1245e2);}
QPushButton#primary:hover {background:#1048e1;}
QPushButton#primary:pressed {background:#0b36b7;}
QPushButton#soft {background:#edf4ff;color:#1759ed;}
QPushButton#soft:hover, QPushButton#quiet:hover {background:#e1ecff;color:#0d4be1;}
QPushButton#quiet {background:transparent;color:#526580;padding:0 6px;}
QPushButton#stamp {background:#edf4ff;color:#164fed;padding:0 10px;}
QPushButton#stamp:hover {background:#d7e6ff;}
QPushButton#stamp:pressed {background:#c0d6ff;}
QPushButton:focus {border:1px solid #82aaff;}
QPushButton:disabled {color:#95a4be;}
QPushButton#primary:disabled {background:#a1bbf0;color:white;}
QLineEdit {border:1px solid #dbe4f3; border-radius:12px; padding:0 12px; color:#132544;
            background:#f6f9ff; selection-background-color:#376ff1;placeholder-text-color:#72829c;}
QLineEdit:focus {background:white;border:1px solid #659bff;}
QLineEdit:disabled {background:#edf2f9;}
QScrollArea, QScrollArea > QWidget > QWidget, QScrollArea > QWidget {border:none;background:transparent;}
QScrollBar:vertical {width:6px;background:transparent;margin:0px;}
QScrollBar::handle:vertical {background:#c9d7eb;border-radius:3px;min-height:26px;}
QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical {height:0px;}
QScrollBar::add-page:vertical, QScrollBar::sub-page:vertical{background:transparent;}
QCheckBox {spacing:5px;color:#475c7d;background:transparent;}
QCheckBox::indicator {border:1px solid #b7c6e2;background:#f8fbff;width:14px;height:14px;border-radius:5px;}
QCheckBox::indicator:checked {background:#1960ff;border:3px solid #bed6ff;width:10px;height:10px;}
"""


def rounded(p,x,y,w,h,r,c):
    p.setPen(NO);p.setBrush(QBrush(c) if not isinstance(c,str) else C(c))
    p.drawRoundedRect(QRectF(x,y,w,h),r,r)


def smooth(p):
    p.setRenderHints(QPainter.Antialiasing|QPainter.TextAntialiasing|QPainter.SmoothPixmapTransform)


class Base(QWidget):
    def paintEvent(self,e):
        p=QPainter(self);smooth(p)
        g=QLinearGradient(0,0,self.width()*.4,self.height())
        for f,c in [(0,'#fafcff'),(.39,'#edf4ff'),(1,'#e2edff')]:g.setColorAt(f,C(c))
        p.fillRect(self.rect(),g)
        p.end()


class Brand(QAbstractButton):
    def __init__(self,fn):
        super().__init__()
        self.setFixedHeight(70);self.setCursor(PTR)
        self.setToolTip("贴只小猪到窗口里")
        self.clicked.connect(lambda:fn())
        self.pig=QPixmap(str(ART/'jump2.png'))
    def paintEvent(self,e):
        p=QPainter(self);smooth(p)
        p.translate(0,0 if self.isDown() else -2)
        p.drawPixmap(9,3,64,64,self.pig)
        p.setFont(font(29,800));p.setPen(C(INK))
        p.drawText(QRectF(80,0,72,70),L,'贴祝')
        p.setBrush(C(BLUE));p.setPen(NO)
        bubble=QPainterPath();bubble.addRoundedRect(QRectF(146,18,31,22),11,11)
        p.drawPath(bubble)
        tail=QPainterPath();tail.moveTo(151,33);tail.lineTo(150,44);tail.lineTo(161,37);tail.closeSubpath()
        p.drawPath(tail)
        p.setBrush(C('#ffffff'))
        for x in (155,162,169):p.drawEllipse(QPointF(x,29),1.75,1.75)
        p.end()


class Hero(QWidget):
    def __init__(self,fn):
        super().__init__()
        self.fun=fn
        self.setSizePolicy(QSizePolicy.Expanding,QSizePolicy.Expanding)
        self.setMinimumHeight(145);self.setMaximumHeight(320)
        self.art=QPixmap(str(ART/'pod.png'))
        self.setCursor(PTR)
        self.setToolTip("点我试试「贴猪」")
    def mouseReleaseEvent(self,e):
        if e.button()==Qt.LeftButton:self.fun()
    def paintEvent(self,e):
        p=QPainter(self);smooth(p)
        w,h=self.width(),self.height()
        p.translate(w/2,h/2)
        f=min(w/600,h/290)
        p.scale(f,f)
        g=QRadialGradient(0,0,270)
        g.setColorAt(0,C('#d8e9ff'));g.setColorAt(.67,C('#f6faff'));g.setColorAt(1,C(255,255,255,0))
        p.save();p.scale(1,.56);p.setPen(NO);p.setBrush(g);p.drawEllipse(QPointF(),280,280);p.restore()
        for i in range(26):
            a=QPainterPath()
            a.moveTo(-440,47-i*3)
            a.cubicTo(-220,-92+i*4,-124,148-i*2,0,38)
            a.cubicTo(130,-55,191,107-i*4,411,-7+i*3)
            c=C('#489dff') if i<13 else C('#5c6df9')
            c.setAlpha(26 if i%8 else 86)
            p.setPen(pen(c,.82));p.setBrush(Qt.NoBrush);p.drawPath(a)
        g=QRadialGradient(0,0,149)
        g.setColorAt(0,C(41,87,168,96));g.setColorAt(1,C(46,104,202,0))
        p.save();p.translate(0,95);p.scale(1,.28);p.setBrush(g);p.setPen(NO);p.drawEllipse(QPointF(),150,150);p.restore()
        p.drawPixmap(-177,-165,354,284,self.art)
        p.end()


class Fav(QPushButton):
    def __init__(self,no,text,active,fn,menu):
        super().__init__()
        self.no=no;self.title=text
        self.active=active
        self.setMinimumWidth(100);self.setFixedHeight(59)
        self.setCursor(PTR)
        self.setToolTip(str(no)+'   ·   右键编辑常用群')
        self.clicked.connect(lambda:fn(no))
        self.setContextMenuPolicy(Qt.CustomContextMenu)
        self.customContextMenuRequested.connect(lambda xy:menu(self.mapToGlobal(xy),no))
    def paintEvent(self,e):
        p=QPainter(self);smooth(p)
        rect=self.rect()
        if self.active or self.underMouse():rounded(p,0,1,rect.width(),57,13,'#ffffff' if self.active else '#f5faff')
        rounded(p,10,12,35,35,11,'#e3eeff' if not self.active else '#1b5cff')
        p.setPen(C('#ffffff' if self.active else BLUE));p.setFont(font(16,700))
        p.drawText(QRectF(10,11,35,35),AC,self.title[:1] if not self.title.isdecimal() else '#')
        p.setPen(C(INK));p.setFont(font(14,600))
        p.drawText(QRectF(54,7,self.width()-57,23),L,p.fontMetrics().elidedText(self.title,Qt.ElideRight,self.width()-61))
        p.setFont(font(12,400,'Segoe UI'));p.setPen(C(MUTE))
        p.drawText(QRectF(54,29,self.width()-56,20),L,str(self.no))
        p.end()


class Row(QWidget):
    def __init__(self,window,m):
        super().__init__()
        self.frame=window;self.msg=m
        self.key=int(m['message_id'])
        self.clock,self.name,self.body=qq.describe(m)
        who=m.get('sender') or {}
        self.match=search_text(' '.join(str(x) for x in (
            self.name,who.get('nickname',''),m.get('user_id',''),who.get('user_id',''),self.body
        )))
        self.setFixedHeight(76)
        self.setMouseTracking(True)
        self.setCursor(PTR)
        self.setToolTip('点开查看消息')
        self.action=button('',self.toggle,'stamp',height=33)
        self.action.setParent(self)
        self.action.setFixedWidth(84)
        self.more=button('',self.menu,'quiet','more',32,'更多回应操作')
        self.more.setParent(self);self.more.setFixedWidth(28)
        self.sync()
    def sync(self):
        down=self.key in self.frame.stamped
        self.action.setText('撤下' if down else '贴祝')
        self.action.setIcon(symbol('undo',BLUE) if down else self.frame.red)
        self.action.setIconSize(QSize(18,18))
        self.action.setToolTip('取消自己对这条消息的祝' if down else '给这条消息贴一个祝')
        self.update()
    def toggle(self):
        self.frame.react(self.key,self.key not in self.frame.stamped)
    def menu(self):
        menu=QMenu(self)
        menu.addAction('查看完整消息',self.showtext)
        menu.addAction('取消我之前贴的祝',lambda:self.frame.react(self.key,False))
        menu.exec(self.more.mapToGlobal(self.more.rect().bottomLeft()))
        menu.deleteLater()
    def showtext(self):
        self.frame.detail(self)
    def resizeEvent(self,e):
        self.action.move(self.width()-123,21)
        self.more.move(self.width()-36,22)
    def mouseReleaseEvent(self,e):
        if e.button()==Qt.LeftButton and self.rect().contains(e.pos()):self.showtext()
    def enterEvent(self,e):
        self.update()
    def leaveEvent(self,e):
        self.update()
    def paintEvent(self,e):
        p=QPainter(self);smooth(p)
        w=self.width()
        stamped=self.key in self.frame.stamped
        hover=self.underMouse()
        if stamped or hover:rounded(p,0,2,w-2,72,14,'#ecf4ff' if stamped else '#f6f9fe')
        else:p.setPen(pen('#edf1f7',1));p.drawLine(63,75,w-14,75)
        colors=[('#e4ecff','#3259b7'),('#ffebe2','#b24d24'),('#e0f4ef','#167869'),('#eee6ff','#7450ad'),('#ffe5ed','#c04668')]
        c1,c2=colors[sum(map(ord,self.name))%5]
        rounded(p,10,16,43,43,21.5,c1)
        p.setPen(C(c2));p.setFont(font(17,600));p.drawText(QRectF(10,15,43,43),AC,self.name[:1])
        p.setFont(font(13,600));p.setPen(C('#435573'))
        nick=p.fontMetrics().elidedText(self.name,Qt.ElideRight,w-300)
        p.drawText(QRectF(66,11,w-211,21),L,nick)
        dx=78+p.fontMetrics().horizontalAdvance(nick)
        p.setPen(C('#72839a'));p.setFont(font(12,400,'Segoe UI'))
        p.drawText(QRectF(dx,11,68,21),L,self.clock)
        if stamped and dx+100<w-135:
            self.frame.red.paint(p,int(dx+61),13,17,17)
        p.setFont(font(16));p.setPen(C(INK))
        p.drawText(QRectF(66,34,w-204,28),L,p.fontMetrics().elidedText(self.body,Qt.ElideRight,w-206))
        p.end()


class PigLayer(QWidget):
    def __init__(self,base):
        super().__init__(base)
        self.setAttribute(Qt.WA_TransparentForMouseEvents)
        self.hide()
        self.t=0
        self.frames=[QPixmap(str(ART/f'jump{i}.png')) for i in range(12)]
        self.timer=QTimer(self)
        self.timer.timeout.connect(self.tick)
    def play(self):
        self.started=time.monotonic()
        self.t=0;self.raise_();self.show();self.timer.start(16);self.update()
    def tick(self):
        self.t=time.monotonic()-self.started
        if self.t>=3.0:
            self.timer.stop();self.hide()
        self.update()
    def paintEvent(self,e):
        p=QPainter(self);smooth(p)
        for i in range(3):
            u=(self.t-.26*i)/2.4
            if not 0<=u<=1:continue
            side=152-i*18
            x=(self.width()+side)*u-side
            y=self.height()-side-18-abs(math.sin(u*math.pi*4))*self.height()*.4
            p.drawPixmap(int(x),int(y),side,side,self.frames[int(u*32+i*2)%12])
        p.end()
