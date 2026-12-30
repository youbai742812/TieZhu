"""贴祝  ·  本地 QQ 群回应助手"""
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE))
from 祝小窗 import *
from PySide6.QtWidgets import QFileDialog, QInputDialog


def choose_client(parent):
    import winreg
    suggested = ""
    for root in (winreg.HKEY_CURRENT_USER,winreg.HKEY_LOCAL_MACHINE):
        for path in (r"SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\QQ.exe",
                     r"SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\App Paths\QQ.exe"):
            try:
                with winreg.OpenKey(root,path) as key:
                    suggested = str(winreg.QueryValueEx(key,None)[0]).strip('"')
            except OSError:
                continue
            if suggested:break
        if suggested:break
    selected, _ = QFileDialog.getOpenFileName(parent,"选择你安装的电脑版 QQ.exe",suggested,"QQ (QQ.exe)")
    if not selected:return None
    path=Path(selected)
    if path.name.casefold()!="qq.exe" or not path.is_absolute():
        raise ValueError("请选中电脑 QQ 安装目录里的 QQ.exe。")
    return path


def client_ready(parent):
    try:
        qq.prepare_local()
        saved=qq.PRIVATE/'qq-path.txt'
        if qq.QQ is None:
            try:
                path=Path(saved.read_text('utf8').strip())
            except OSError:
                path=None
            if path is None or not path.is_absolute() or path.name.casefold()!='qq.exe':
                path=choose_client(parent)
                if not path:return False
                saved.write_text(str(path),encoding='utf8')
            qq.QQ=path
        if qq.CURRENT_ACCOUNT:return True
        try:
            accounts=qq.local_accounts()
        except OSError:
            accounts=[]
        if len(accounts)==1:
            num=accounts[0]
        elif accounts:
            num,ok=QInputDialog.getItem(parent,'选择 QQ 账号','请选择当前已登录的账号',accounts,0,False)
            if not ok:return False
        else:
            num,ok=QInputDialog.getText(parent,'选择 QQ 账号','没在文档目录识别到账号，请填当前已登录的 QQ 号')
            if not ok:return False
        num=num.strip()
        if not re.fullmatch('[1-9][0-9]{4,10}',num):
            raise ValueError('请填写当前登录的数字 QQ 号。')
        qq.CURRENT_ACCOUNT=num
        return True
    except (OSError,RuntimeError,ValueError) as ex:
        QMessageBox.warning(parent,'贴祝',str(ex))
        return False



def strip_layout(lay):
    while lay.count():
        child=lay.takeAt(0).widget()
        if child is not None:
            child.hide()
            child.deleteLater()


def pane():
    scroll=QScrollArea()
    scroll.setWidgetResizable(True)
    scroll.setHorizontalScrollBarPolicy(Qt.ScrollBarAlwaysOff)
    sc=QWidget()
    scroll.setWidget(sc)
    return scroll,box(sc,m=(0,0,5,0))


class Window(QMainWindow):
    def __init__(self,session_factory=qq.Session,store=None,simulation=False):
        super().__init__()
        self.factory=session_factory
        self.demo=simulation
        self.store=store or qq.PRIVATE/'starred-groups.json'
        self.pins={}
        if not simulation:
            try:
                source=json.loads(self.store.read_text('utf8'))
                self.pins={int(n):qq.clean(t,24) for n,t in source.items() if re.fullmatch('[1-9][0-9]{3,11}',n)}
            except (OSError,ValueError,TypeError,AttributeError):pass
        self.session=self.group=self.job=None
        self.rows={};self.stamped=set();self.messages={}
        self.reached_start=False
        self.last_press=(None,0.)
        self.pending=self.closing=False
        self.action='';self.cancel=Event()
        self.worker=ThreadPoolExecutor(max_workers=1)
        self.setWindowTitle("贴祝")
        self.red=QIcon(str(qq.BASE/'zhu.ico'))
        self.setWindowIcon(self.red)
        self.setStyleSheet(CSS)
        self.setMinimumSize(768,522)
        available=QApplication.primaryScreen().availableGeometry()
        self.resize(min(1000,available.width()-36),min(712,available.height()-55))
        self.base=Base()
        self.setCentralWidget(self.base)
        main=box(self.base,False,(17,15,16,15),15)
        rail=QWidget();rail.setFixedWidth(209)
        main.addWidget(rail)
        left=box(rail,m=(1,3,0,4))
        self.brand=Brand(self.pigs)
        left.addWidget(self.brand);left.addSpacing(14)
        self.opener=button("  打开群聊",self.welcome,'soft','plus',44)
        left.addWidget(self.opener);left.addSpacing(24)
        line=QHBoxLayout()
        cap=label("常用群",13,MUTE,600)
        line.addSpacing(9);line.addWidget(cap);line.addStretch()
        left.addLayout(line);left.addSpacing(9)
        scroll,self.favlist=pane()
        left.addWidget(scroll,1)
        self.status=label('',13,BLUE,600)
        self.status.setAlignment(AC);left.addWidget(self.status)
        left.addSpacing(7)
        self.end=button("  断开并清缓存",self.disconnect,'quiet','power')
        left.addWidget(self.end);left.addSpacing(8)
        lead=label("闲置 3 分钟自动断开",12,MUTE)
        lead.setAlignment(AC);left.addWidget(lead)
        self.card=QFrame();self.card.setObjectName("board")
        main.addWidget(self.card,1)
        page=box(self.card)
        self.stack=QStackedWidget();page.addWidget(self.stack,1)
        self.home=QWidget();self.chat=QWidget()
        self.stack.addWidget(self.home);self.stack.addWidget(self.chat)
        enter=box(self.home,m=(0,12,0,16))
        enter.addStretch(2)
        self.hero=Hero(self.pigs);enter.addWidget(self.hero,8)
        intro=label('今天，祝谁？',33,INK,800);intro.setAlignment(AC)
        enter.addWidget(intro);enter.addSpacing(9)
        subtitle=label('输入 QQ 群号，给群友的消息贴个祝。',15,MUTE)
        subtitle.setAlignment(AC);enter.addWidget(subtitle);enter.addSpacing(25)
        form=QWidget();form.setMaximumWidth(550)
        fl=box(form,False,(18,0,18,0),10)
        self.entry=field("输入或粘贴群号",50)
        self.entry.setMaxLength(128)
        self.entry.returnPressed.connect(self.go)
        fl.addWidget(self.entry,1)
        self.enter=button(' 载入消息',self.go,'primary','next',50)
        self.enter.setLayoutDirection(Qt.RightToLeft)
        self.enter.setMinimumWidth(130)
        fl.addWidget(self.enter)
        line=QHBoxLayout()
        line.addStretch(1);line.addWidget(form,12);line.addStretch(1)
        enter.addLayout(line);enter.addSpacing(13)
        self.back=button("返回当前群",self.back_to_chat,'quiet')
        enter.addWidget(self.back,0,AC)
        enter.addStretch(3)
        sub=label('仅保存你加星的群号和备注  ·  本机连接由 NeroNet 提供',12,'#7586a2')
        sub.setAlignment(AC);enter.addWidget(sub)
        msgs=box(self.chat,m=(24,22,20,0),sp=9)
        head=QHBoxLayout();head.setSpacing(8)
        bits=QVBoxLayout()
        self.title=label('',23,INK,700)
        self.title.setSizePolicy(QSizePolicy.Ignored,QSizePolicy.Fixed)
        self.sub=label('',12,MUTE)
        bits.addWidget(self.title);bits.addWidget(self.sub)
        bits.setSpacing(2);head.addLayout(bits,1)
        self.pin=button(' 常用',self.star,'soft','star',35,'收藏当前群，或更改备注')
        self.refresh=button(' 刷新',lambda:self.fetch(self.group),'soft','refresh',35,'刷新  F5')
        head.addWidget(self.pin);head.addWidget(self.refresh)
        msgs.addLayout(head);msgs.addSpacing(2)
        search=QHBoxLayout();search.setSpacing(12)
        self.find=field("搜群成员、QQ 号或内容   Ctrl+F",40)
        self.find.addAction(symbol('search',MUTE),QLineEdit.LeadingPosition)
        self.find.textChanged.connect(self.filter)
        search.addWidget(self.find,1)
        self.auto=QCheckBox('每 15 秒刷新');self.auto.setFont(font(13))
        self.auto.toggled.connect(self.reset_update)
        search.addWidget(self.auto)
        msgs.addLayout(search)
        self.result=label('',12,MUTE);msgs.addWidget(self.result)
        self.scroll,self.feed=pane()
        msgs.addWidget(self.scroll,1)
        self.nohits=label('没有匹配的消息。可以加载更早的记录再试。',14,MUTE)
        self.nohits.setAlignment(AC);msgs.addWidget(self.nohits,1);self.nohits.hide()
        self.older=button('加载更早的消息',self.more,'quiet',height=31)
        msgs.addWidget(self.older,0,AC)
        self.hint=label('',13,BLUE,500);self.hint.setAlignment(AC);self.hint.setWordWrap(True)
        self.hint.setMinimumHeight(34)
        self.hint.setContentsMargins(18,3,18,8)
        page.addWidget(self.hint)
        self.fx=PigLayer(self.base)
        self.last=time.monotonic();self.reset_update()
        self.timer=QTimer(self);self.timer.setInterval(1000);self.timer.timeout.connect(self.pulse)
        if not simulation:self.timer.start()
        QApplication.instance().installEventFilter(self)
        for combo,call in [('Ctrl+L',self.welcome),('Ctrl+F',self.searchfocus),('F5',lambda:self.fetch(self.group))]:
            k=QShortcut(QKeySequence(combo),self)
            k.activated.connect(call)
        self.pinned();self.welcome()
    def resizeEvent(self,e):
        super().resizeEvent(e)
        if hasattr(self,'fx'):self.fx.setGeometry(self.base.rect())
        if hasattr(self,'title') and self.group:QTimer.singleShot(0,self.caption)
    def pigs(self):
        self.fx.setGeometry(self.base.rect())
        self.fx.play()
    def eventFilter(self,obj,event):
        if event.type() in (QEvent.MouseButtonPress,QEvent.Wheel,QEvent.KeyPress,QEvent.TouchBegin):
            self.last=time.monotonic()
        return False
    def pulse(self):
        if self.pending or self.closing:return
        now=time.monotonic()
        if self.session and now-self.last>180:
            self.disconnect()
        elif (self.group and self.auto.isChecked() and now>=self.next and self.stack.currentWidget()==self.chat
              and not self.isMinimized() and not QApplication.activeModalWidget() and not QApplication.activePopupWidget()):
            if self.scroll.verticalScrollBar().value()<4 and not self.scroll.underMouse():self.fetch(self.group,auto=True)
    def reset_update(self,*_):
        self.next=time.monotonic()+15
    def notice(self,text='',err=False):
        self.hint.setStyleSheet('color:'+('#bc3147' if err else BLUE)+';background:transparent;')
        self.hint.setText(text)
    def stamp_status(self):
        self.status.setText('●   演示群聊' if self.demo else ('●   QQ  尾号 '+self.session.user[-4:] if self.session and self.group else '○   当前未连接'))
    def enabled(self):
        for el in (self.pin,self.refresh,self.older,self.entry,self.enter,self.opener,self.back):
            el.setEnabled(not self.pending)
        self.end.setEnabled(bool(self.session) and not self.pending)
        self.back.setVisible(bool(self.group))
        self.stamp_status()
        self.scroll.setEnabled(not self.pending or self.action=='auto')
        self.older.setVisible(bool(self.messages) and self.can_older())
    def welcome(self):
        if self.pending:return
        self.stack.setCurrentWidget(self.home)
        self.notice()
        self.entry.setFocus();self.entry.selectAll()
        self.enabled()
    def back_to_chat(self):
        if self.group:
            self.stack.setCurrentWidget(self.chat)
            self.caption()
            self.notice()
    def searchfocus(self):
        self.back_to_chat()
        if self.group:self.find.setFocus();self.find.selectAll()
    def go(self):
        if self.pending:return
        val=self.entry.text().strip()
        match=re.fullmatch(r'(?:QQ群号|群号|QQ群)?[\s:：]*([1-9][0-9]{3,11})',val,re.I)
        if not match:self.notice("这里需要填数字群号，在 QQ 群聊设置里可以复制。",True);return
        self.fetch(int(match[1]))
    def pinned(self):
        strip_layout(self.favlist)
        self.favlist.setSpacing(4)
        self.favs={}
        for no,name in self.pins.items():
            btn=Fav(no,name,self.group==no,self.fetch,self.pinmenu)
            self.favs[no]=btn
            self.favlist.addWidget(btn)
        if not self.pins:
            hint=label("群聊打开后，点右上角的\n☆ 加入常用群。",13,MUTE)
            hint.setContentsMargins(9,9,0,0)
            self.favlist.addWidget(hint)
        self.favlist.addStretch()
        self.caption()
    def caption(self):
        if not self.group:return
        n=self.group in self.pins
        text=self.pins.get(self.group,'群聊 '+str(self.group))
        self.title.setToolTip(text)
        self.title.setText(self.title.fontMetrics().elidedText(text,Qt.ElideRight,max(180,self.title.width()-4)))
        self.pin.setIcon(symbol('pin' if n else 'star',BLUE))
        self.pin.setText(' 已收藏' if n else ' 常用')
        self.sub.setText(('群号 '+str(self.group)+'    ·    ' if n else '')+'最新消息在上方')
    def dialog(self,title):
        d=QDialog(self);d.setWindowTitle(title)
        d.setMinimumWidth(375)
        lay=box(d,m=(22,18,22,20),sp=12)
        lay.addWidget(label(title,20,INK,700))
        return d,lay
    def star(self):
        if not self.group:return
        if self.group in self.pins:
            self.pinmenu(self.pin.mapToGlobal(self.pin.rect().bottomLeft()),self.group)
        else:self.editpin(self.group)
    def pinmenu(self,pt,no):
        if self.pending:return
        m=QMenu(self)
        m.addAction('修改群备注',lambda:self.editpin(no))
        m.addAction('从常用群移除',lambda:self.setpin(no,None))
        m.exec(pt)
        m.deleteLater()
    def editpin(self,no):
        d,lay=self.dialog('常用群备注' if no in self.pins else '加入常用群')
        lay.addWidget(label(f'群号 {no}   ·   备注仅自己可见',13,MUTE))
        name=field('给群起个名字（选填）');name.setText(self.pins.get(no,''));name.setMaxLength(24)
        lay.addWidget(name)
        name.returnPressed.connect(d.accept)
        lay.addWidget(button('保存',d.accept,'primary',height=41))
        name.setFocus()
        if d.exec()==QDialog.Accepted:self.setpin(no,name.text().strip() or str(no))
        d.deleteLater()
    def setpin(self,no,name):
        old=self.pins.copy()
        if name is None:self.pins.pop(no,None)
        else:self.pins[no]=name
        if not self.demo:
            try:
                f=self.store.with_suffix('.tmp')
                f.write_text(json.dumps(self.pins,ensure_ascii=False),encoding='utf8')
                f.replace(self.store)
            except OSError:
                self.pins=old;self.notice('没能保存常用群，请检查目录的写入权限。',True);return
        self.pinned()
        self.notice('已移出常用群。' if name is None else '已加入常用群，下次点左边的群名就能打开。')
    def detail(self,row):
        d,lay=self.dialog(row.name)
        d.setMinimumWidth(440)
        title=label('群号 '+str(self.group)+'    ·    '+row.clock,13,MUTE)
        lay.addWidget(title)

        body=QPlainTextEdit()
        body.setReadOnly(True)
        body.setFont(font(16))
        body.setStyleSheet("QPlainTextEdit { background:#f5f8ff; color:#101c36; border:0; border-radius:14px; padding:9px; }")
        body.setPlainText(row.body)
        body.setMinimumHeight(150)
        lay.addWidget(body)
        b=button('撤下我的祝' if row.key in self.stamped else '贴祝',d.accept,'primary',height=41)
        lay.addWidget(b)
        group=self.group
        if d.exec()==QDialog.Accepted and group==self.group:row.toggle()
        d.deleteLater()
    def start(self,name,fn,done,msg):
        if self.pending:return
        self.pending=True;self.action=name;self.notice(msg);self.enabled()
        self.job=self.worker.submit(fn)
        self.callback=done
        QTimer.singleShot(50,self.check)
    def check(self):
        if not self.job.done():
            QTimer.singleShot(55,self.check);return
        self.pending=False
        action=self.action
        self.reset_update()
        if action!='auto':self.last=time.monotonic()
        try:
            self.callback(self.job.result())
        except Exception as ex:
            self.auto.setChecked(False)
            if not self.session:
                self.wipe();self.welcome()
            text=str(ex)
            if isinstance(ex,TimeoutError):
                text="请求超时。请到 QQ 看一下结果，贴祝不会自动重发。"
            self.notice(qq.clean(text,112),True)
            if action=='drop' and self.closing:
                QMessageBox.warning(self,"贴祝","服务未能正常停止，请使用「停止贴祝」。")
                self.closing=False
        self.enabled()
        if self.closing:self.close()
    def drop(self):
        if self.session:
            self.session.close();self.session=None
    def request(self,no,before):
        if not self.session or self.session.group!=no:
            self.drop()
            self.session=self.factory(no)
            try:self.session.start(self.cancel.is_set)
            except Exception:
                self.drop();raise
        if self.cancel.is_set():return []
        try:return self.session.api.recent(no,self.session.user,before)
        except Exception:
            if no!=self.group:self.drop()
            raise
    def fetch(self,no,auto=False,before=0):
        if self.pending or not no or self.closing:return
        if not self.demo and not client_ready(self):return
        changed=no!=self.group
        if changed:
            self.wipe()
            self.welcome();self.entry.setText(str(no))
        self.start('auto' if auto else 'load',lambda:self.request(no,before),
                   lambda data:self.present(no,data,bool(before),auto),
                   "正在连接本机 QQ，请保持登录…" if changed else ('正在加载更早消息…' if before else '正在刷新…'))
    def present(self,no,rows,more=False,auto=False):
        if self.closing:return
        self.group=no
        self.stack.setCurrentWidget(self.chat)
        self.entry.clear()
        old=self.scroll.verticalScrollBar().value()
        incoming={int(m['message_id']):m for m in rows}
        fresh=bool(incoming.keys()-self.messages.keys())
        if more:self.reached_start=not fresh
        elif not auto:self.reached_start=False
        if not more:
            self.messages={**self.messages,**incoming}
        else:
            self.messages.update(incoming)
        ordered=sorted(self.messages.values(),key=lambda m:(int(m['time']),int(m.get('message_seq') or 0)),reverse=True)
        self.messages={int(m['message_id']):m for m in ordered[:300]}
        self.stamped.intersection_update(self.messages)
        if not auto or fresh:
            strip_layout(self.feed)
            self.rows={}
            for k,m in self.messages.items():
                widget=Row(self,m);self.rows[k]=widget;self.feed.addWidget(widget)
            self.feed.addStretch()
            self.filter()
            if not auto:self.pinned()
            QTimer.singleShot(0,lambda:self.scroll.verticalScrollBar().setValue(old if more else 0))
            QTimer.singleShot(0,self.caption)
        if not self.messages:self.notice('暂时没收到消息，检查群号或稍后刷新。')
        elif more and not fresh:self.notice('已经到最早能读取的消息了。')
        elif len(self.messages)>=300:self.notice('已显示最近 300 条消息。')
        else:self.notice('已刷新' if auto else '点消息看全文，点右边的「贴祝」直接回应。')
    def filter(self,*_):
        term=search_text(self.find.text().strip())
        hits=0
        for r in self.rows.values():
            show=not term or term in r.match
            r.setVisible(show)
            hits+=int(show)
        self.scroll.setVisible(bool(hits));self.nohits.setVisible(not hits)
        self.nohits.setText('没有匹配的消息，可以加载更早的记录再试。' if term else '还没有可显示的消息。')
        self.result.setText((f'找到 {hits} 条    ·    ' if term else '')+f'已载入 {len(self.rows)} 条消息')
        self.scroll.verticalScrollBar().setValue(0)
    def can_older(self):
        seq=[int(m.get('message_seq') or 0) for m in self.messages.values() if int(m.get('message_seq') or 0)>0]
        return not self.reached_start and len(self.messages)<300 and min(seq,default=0)>1
    def more(self):
        seq=[int(m.get('message_seq') or 0) for m in self.messages.values() if int(m.get('message_seq') or 0)>0]
        if seq and min(seq)>1:self.fetch(self.group,before=min(seq)-1)
    def react(self,key,add):
        if self.pending or self.closing or not self.group or key not in self.rows or self.stack.currentWidget()!=self.chat:return
        g,s=self.group,self.session
        now=time.monotonic()
        if key==self.last_press[0] and now-self.last_press[1] < .42:return
        self.last_press=(key,now)
        if not s or s.group!=g:return
        name=self.rows[key].name
        def done(_):
            if add:self.stamped.add(key)
            else:self.stamped.discard(key)
            self.rows[key].sync()
            self.notice(f'已给 {name} 贴祝。点「撤下」即可取消。' if add else '已取消你在这条消息上的祝。')
        self.start('react',lambda:s.api.react(s.user,g,key,add),done,'正在贴祝…' if add else '正在撤下…')
    def wipe(self):
        self.group=None;self.stamped.clear();self.messages.clear();self.rows.clear()
        self.reached_start=False
        self.last_press=(None,0.)
        strip_layout(self.feed)
        self.find.clear();self.entry.clear();self.auto.setChecked(False);self.pinned()
    def disconnect(self):
        if self.pending:return
        for el in (QApplication.activePopupWidget(),QApplication.activeModalWidget()):
            if el is not None and self.isAncestorOf(el):el.close()
        self.wipe();self.welcome()
        self.start('drop',self.drop,lambda _:self.notice('已断开。本次缓存已清理。'),'正在断开并清理缓存…')
    def closeEvent(self,event):
        if self.pending or self.session:
            self.closing=True;self.cancel.set()
            event.ignore()
            if self.pending:self.notice('操作结束后将断开并关闭。')
            else:self.disconnect()
            return
        self.timer.stop()
        QApplication.instance().removeEventFilter(self)
        self.worker.shutdown(wait=False)
        event.accept()


def main():
    app=QApplication.instance() or QApplication(sys.argv)
    app.setStyle('Fusion');app.setFont(font(14))
    if '--stop' in sys.argv:
        try:
            qq.stop_session();QMessageBox.information(None,'贴祝','本地贴祝服务已停止。')
        except Exception as ex:QMessageBox.warning(None,'贴祝',str(ex))
        return
    if '--choose' in sys.argv:
        try:
            qq.prepare_local()
            target=choose_client(None)
            if not target:return
            (qq.PRIVATE/'qq-path.txt').write_text(str(target),encoding='utf8')
            qq.QQ=target
        except (ValueError,OSError,RuntimeError) as ex:
            QMessageBox.warning(None,'贴祝',str(ex))
            return
    window=Window();window.show()
    try:app.exec()
    finally:
        window.cancel.set();window.worker.shutdown(wait=True);window.drop()


if __name__=='__main__':main()
