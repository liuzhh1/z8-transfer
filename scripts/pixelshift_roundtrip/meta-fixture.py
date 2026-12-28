"""Constructs EXIF headers only, never claims to provide camera pixels or a real burst."""
import struct, pathlib
def pack(fmt,*v):return struct.pack('<'+fmt,*v)
def tiffdirs(ds):
    roots=[];pos=8
    for d in ds:roots.append(pos);pos+=2+12*len(d)+4
    blob=bytearray(b'II'+pack('HI',42,8)+bytes(pos-8))
    sizes={1:1,2:1,3:2,4:4,5:8,7:1}
    for off,d in zip(roots,ds):
        blob[off:off+2]=pack('H',len(d));off+=2
        for tag,(typ,s) in sorted(d.items()):
            if callable(s):s=s(roots)
            c=len(s)//sizes[typ]
            if len(s)>4:
                value=pack('I',len(blob));blob+=s
                if len(blob)%2:blob+=b'\0'
            else:value=s.ljust(4,b'\0')
            blob[off:off+12]=pack('HHI',tag,typ,c)+value;off+=12
    return blob
for i,(dx,dy) in enumerate(((0,0),(1,0),(0,1),(1,1)),1):
    rat=lambda n:pack('II',n,1)
    mk=tiffdirs([{0x5e:(7,b'0100'+bytes((1,i))+bytes(22)),0x56:(7,b'0100'+pack('III',0x3316322,i,1)),0x54:(7,b'0100'+pack('iiii',-dx*256,256,-dy*256,256)),0xa7:(4,pack('I',10000+i)),0x1d:(2,b'fixture\0'),0x45:(3,pack('HHHH',12,8,8256,5504)),0x3d:(3,pack('HHHH',1008,1008,1008,1008)),0x0c:(5,rat(1)*4)}])
    header=tiffdirs([{0x110:(2,b'NIKON Z 8\0'),0x112:(3,pack('H',1)),0x8769:(4,lambda roots:pack('I',roots[1]))},{0x829a:(5,rat(1)),0x829d:(5,rat(1)),0x8827:(3,pack('H',64)),0x920a:(5,rat(50)),0x927c:(7,b'Nikon\0\x02\x11\0\0'+mk)}])
    pathlib.Path('tests-out/phase%d.test-tiff' % i).write_bytes(header)
