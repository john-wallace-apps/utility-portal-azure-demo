#!/bin/bash
# atmoz/sftp runs /etc/sftp.d/* at start. A named volume mounted on the inbox arrives owned by root,
# so the demo user could not upload; hand it to the demo user (the chroot home itself stays root's).
chown demo:users /home/demo/inbox
