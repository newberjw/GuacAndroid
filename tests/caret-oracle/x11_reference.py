"""Read a tiny actual X11 root-image region in RAM in the disposable lab.
No screenshots, pixels or application text are written or returned to Android.
The Unix socket is reached through the owned container's proc root; no X server
settings, listeners, authentication or filesystem mappings are changed.
"""
import socket,struct,subprocess

class XImage:
    def __init__(self):
        pid=subprocess.check_output(['docker','inspect','--format','{{.State.Pid}}','guacandroid_stock_lab-target-1'],text=True).strip()
        if not pid.isdigit() or int(pid)<=0:raise RuntimeError('Lab target unavailable')
        self.s=socket.socket(socket.AF_UNIX,socket.SOCK_STREAM);self.s.settimeout(3)
        self.s.connect('/proc/'+pid+'/root/tmp/.X11-unix/X1')
        self.s.sendall(struct.pack('<BBHHHHH',ord('l'),0,11,0,0,0,0))
        head=self.read(8);size=struct.unpack_from('<H',head,6)[0];data=self.read(size*4)
        if head[0]!=1:raise RuntimeError('Local X11 reference unavailable')
        vendor=struct.unpack_from('<H',data,16)[0];count=data[21];self.order=data[22]
        offset=32+((vendor+3)//4)*4
        self.formats={data[offset+i*8]:(data[offset+i*8+1],data[offset+i*8+2]) for i in range(count)}
        offset+=count*8;self.root=struct.unpack_from('<I',data,offset)[0]
        self.width,self.height=struct.unpack_from('<HH',data,offset+20)
    def read(self,n):
        result=b''
        while len(result)<n:
            b=self.s.recv(n-len(result))
            if not b:raise RuntimeError('X11 reference closed')
            result+=b
        return result
    def evidence(self,x,y,w,h):
        # Root size can change twice during connect/configure. Setup geometry is
        # not current geometry (X11 GetGeometry, opcode 14). Missing transition
        # pixels are inconclusive; they must not kill the independent reference.
        self.s.sendall(struct.pack('<BBHI',14,0,2,self.root))
        geometry=self.read(32)
        if geometry[0]!=1:raise RuntimeError('X11 geometry request failed')
        self.width,self.height=struct.unpack_from('<HH',geometry,16)
        if x<0 or y<0 or x+w>self.width or y+h>self.height:return 0,0
        self.s.sendall(struct.pack('<BBHIhhHHI',73,2,5,self.root,x,y,w,h,0xffffffff))
        head=self.read(32)
        if head[0]==0 and head[1]==8:return 0,0 # BadMatch: resized between requests.
        if head[0]!=1:raise RuntimeError('X11 image request failed')
        a=self.read(struct.unpack_from('<I',head,4)[0]*4)
        bpp,pad=self.formats[head[1]]
        if self.order!=0 or bpp!=32:raise RuntimeError('Unsupported reference pixel format')
        stride=((w*bpp+pad-1)//pad)*(pad//8);colored=0;rows=0
        for row in range(h):
            visible=False
            for col in range(w):
                i=row*stride+col*4;b,g,r=a[i:i+3]
                if r>180 and g<80 and b>180:colored+=1
                if 2<=col<w-2:
                    gray=lambda k:(a[k+2]*77+a[k+1]*150+a[k]*29)>>8
                    if max(abs(gray(i)-gray(i-8)),abs(gray(i)-gray(i+8)))>65:visible=True
            if visible:rows+=1
        return colored,rows
    def close(self):self.s.close()
