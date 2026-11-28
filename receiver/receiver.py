#!/usr/bin/env python3
"""UDP receiver: raw PCM S16_LE, 48 kHz stereo."""
import argparse,signal,socket,subprocess,sys
RATE=48000;CHANNELS=2;FRAME=4;PORT=5005
def main():
 p=argparse.ArgumentParser(description="Shefo Sound System stereo UDP receiver");p.add_argument("--host",default="0.0.0.0");p.add_argument("--port",type=int,default=PORT);p.add_argument("--device",default="default");a=p.parse_args()
 if not 1<=a.port<=65535:p.error("port must be 1..65535")
 try:player=subprocess.Popen(["aplay","-q","-D",a.device,"-t","raw","-f","S16_LE","-r",str(RATE),"-c",str(CHANNELS)],stdin=subprocess.PIPE,bufsize=0)
 except FileNotFoundError:print("Install alsa-utils: sudo apt install alsa-utils",file=sys.stderr);return 1
 except OSError as e:print(f"Could not start aplay: {e}",file=sys.stderr);return 1
 sock=socket.socket(socket.AF_INET,socket.SOCK_DGRAM);sock.setsockopt(socket.SOL_SOCKET,socket.SO_RCVBUF,262144)
 try:sock.bind((a.host,a.port))
 except OSError as e:player.terminate();print(f"UDP bind failed: {e}",file=sys.stderr);return 1
 running=True
 def stop(_s,_f):
  nonlocal running
  running=False
 signal.signal(signal.SIGINT,stop);signal.signal(signal.SIGTERM,stop);print(f"Listening UDP {a.host}:{a.port}; PCM S16_LE {RATE} Hz stereo -> {a.device}",flush=True)
 try:
  while running:
   try:data,_=sock.recvfrom(4096)
   except InterruptedError:continue
   n=len(data)-len(data)%FRAME
   if n and player.stdin:
    try:player.stdin.write(data[:n])
    except (BrokenPipeError,OSError):print(f"aplay stopped: {player.poll()}",file=sys.stderr);return 1
 except OSError as e:
  if running:print(f"UDP receive failed: {e}",file=sys.stderr);return 1
 finally:
  sock.close()
  if player.stdin:
   try:player.stdin.close()
   except OSError:pass
  if player.poll() is None:
   player.terminate()
   try:player.wait(timeout=2)
   except subprocess.TimeoutExpired:player.kill();player.wait()
  print("Receiver stopped.",flush=True)
 return 0
if __name__=="__main__":raise SystemExit(main())
