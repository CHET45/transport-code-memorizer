// Shizuku user service — runs in a shell-privileged process.
package com.transit.saver.shizuku;

interface IUserService {
    void destroy() = 16777114;
    String exec(String command) = 1;
}
