#!/usr/bin/env python3
"""ÖzgürNet Desktop GUI - tek tuşlu yerel DPI-bypass proxy."""
import threading
import tkinter as tk
from tkinter import messagebox
import socket

# import core from ozgurnet.py
import os, sys
sys.path.insert(0, os.path.dirname(__file__))
import ozgurnet as core

class App:
    def __init__(self, root):
        self.root = root
        root.title('ÖzgürNet')
        root.geometry('360x420')
        root.configure(bg='#101418')
        root.resizable(False, False)

        self.server = None
        self.thread = None
        self.running = False
        self.port = 8080

        tk.Label(root, text='ÖzgürNet', fg='white', bg='#101418',
                 font=('Arial', 28, 'bold')).pack(pady=(36, 4))
        tk.Label(root, text='Açık internet, tek dokunuş', fg='#B0BEC5', bg='#101418',
                 font=('Arial', 11)).pack(pady=(0, 18))

        self.status = tk.Label(root, text='Bağlantı kapalı', fg='#CFD8DC', bg='#101418',
                               font=('Arial', 14, 'bold'))
        self.status.pack(pady=(0, 24))

        self.btn = tk.Button(root, text='AÇ', command=self.toggle,
                             fg='white', bg='#1E88A8', activebackground='#156C86',
                             activeforeground='white', font=('Arial', 20, 'bold'),
                             width=8, height=3, bd=0, highlightthickness=0, cursor='hand2')
        self.btn.pack(pady=10)

        self.info = tk.Label(root, text=f'Yerel proxy: 127.0.0.1:{self.port}\n'
                                        'Açınca sistem/tarayıcı proxy\'sini\n'
                                        '127.0.0.1:8080 yap.',
                             fg='#90A4AE', bg='#101418', font=('Arial', 9), justify='center')
        self.info.pack(side='bottom', pady=24)

        root.protocol('WM_DELETE_WINDOW', self.on_close)

    def toggle(self):
        if self.running:
            self.stop()
        else:
            self.start()

    def start(self):
        try:
            srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            srv.bind(('127.0.0.1', self.port))
            srv.listen(200)
            self.server = srv
        except OSError as e:
            messagebox.showerror('ÖzgürNet', f'Port {self.port} kullanılamıyor:\n{e}')
            return
        self.running = True
        self.status.config(text='Bağlantı açık', fg='#7CE7C4')
        self.btn.config(text='KAPAT', bg='#2E7D5B', activebackground='#25664A')
        self.thread = threading.Thread(target=self._serve, daemon=True)
        self.thread.start()

    def _serve(self):
        while self.running and self.server:
            try:
                self.server.settimeout(1.0)
                c, a = self.server.accept()
                t = threading.Thread(target=core.handle, args=(c, a), daemon=True)
                t.start()
            except socket.timeout:
                continue
            except Exception:
                break

    def stop(self):
        self.running = False
        s = self.server
        self.server = None
        if s:
            try:
                s.close()
            except Exception:
                pass
        self.status.config(text='Bağlantı kapalı', fg='#CFD8DC')
        self.btn.config(text='AÇ', bg='#1E88A8', activebackground='#156C86')

    def on_close(self):
        self.stop()
        self.root.destroy()

if __name__ == '__main__':
    root = tk.Tk()
    App(root)
    root.mainloop()
