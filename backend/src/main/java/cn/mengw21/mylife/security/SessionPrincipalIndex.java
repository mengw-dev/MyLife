package cn.mengw21.mylife.security;

import jakarta.servlet.http.HttpSession;

public interface SessionPrincipalIndex {
    void register(HttpSession session, long userId);
}
