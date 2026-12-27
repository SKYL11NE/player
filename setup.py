import os
R='android/app/src/main/res/'
def w(p,s):
    os.makedirs(os.path.dirname(R+p),exist_ok=True); open(R+p,'w').write(s)
A='xmlns:android="http://schemas.android.com/apk/res/android"'
def text(i,size,color): return f'<TextView android:id="@+id/{i}" android:layout_width="match_parent" android:layout_height="wrap_content" android:singleLine="true" android:ellipsize="end" android:textSize="{size}sp" android:textColor="{color}"/>'
def btn(i,icon): return f'<ImageButton android:id="@+id/{i}" android:layout_width="0dp" android:layout_height="40dp" android:layout_weight="1" android:background="@android:color/transparent" android:src="@android:drawable/ic_media_{icon}" android:contentDescription="{i}"/>'
def img(wd,h,extra=''): return f'<ImageView android:id="@+id/art" android:layout_width="{wd}" android:layout_height="{h}" {extra} android:scaleType="centerCrop" android:src="@mipmap/ic_launcher" android:contentDescription="art"/>'
def box(o,body,extra): return f'<LinearLayout {extra} android:orientation="{o}">{body}</LinearLayout>'
def root(o,body): return box(o,body,f'{A} android:id="@+id/root" android:layout_width="match_parent" android:layout_height="match_parent" android:padding="10dp" android:gravity="center" android:background="@drawable/w_bg"')
names=text('title',14,'#FFFFFF')+text('artist',12,'#AAAAAA')
row=box('horizontal',btn('prev','previous')+btn('toggle','play')+btn('next','next'),'android:layout_width="match_parent" android:layout_height="wrap_content"')
col=lambda b:box('vertical',b,'android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:layout_marginStart="10dp"')
w('drawable/w_bg.xml',f'<shape {A}><solid android:color="#E6161616"/><corners android:radius="28dp"/><stroke android:width="1dp" android:color="#55FFFFFF"/></shape>')
w('layout/w_square.xml',root('vertical',img('match_parent','0dp','android:layout_weight="1"')+names+row))
w('layout/w_wide.xml',root('horizontal',img('90dp','90dp')+col(names+row)))
w('layout/w_small.xml',root('horizontal',col(names)+box('horizontal',btn('toggle','play'),'android:layout_width="48dp" android:layout_height="wrap_content"')))
extra=''
for cls,n,wd,h,cw,ch in [('Square','square',110,110,2,2),('Wide','wide',250,110,4,2),('Small','small',110,40,2,1)]:
    w(f'xml/w_{n}.xml',f'<appwidget-provider {A} android:minWidth="{wd}dp" android:minHeight="{h}dp" android:targetCellWidth="{cw}" android:targetCellHeight="{ch}" android:initialLayout="@layout/w_{n}" android:previewLayout="@layout/w_{n}"/>')
    extra+=f'<receiver android:name="com.skyline.player.MainActivity${cls}" android:exported="true" android:label="Skyline {cw}x{ch}"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/w_{n}"/></receiver>'
extra+='<service android:name="com.skyline.player.MainActivity$Player" android:exported="false" android:foregroundServiceType="mediaPlayback"/>'
p='android/app/src/main/AndroidManifest.xml'
s=open(p).read().replace('</application>',extra+'</application>')
s=s.replace('</manifest>','<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/><uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"/></manifest>')
open(p,'w').write(s)

import json
c='android/app/src/main/assets/capacitor.config.json'
j=json.load(open(c))
j['plugins']={'SystemBars':{'insetsHandling':'disable'}}
json.dump(j,open(c,'w'))
