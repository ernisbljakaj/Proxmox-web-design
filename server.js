
require("dotenv").config();

const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const jwt = require("jsonwebtoken");
const rateLimit = require("express-rate-limit");
const crypto = require("crypto");

const {
    loginUser,
    getUserVMs,
    testConnection
} = require("./proxmox");

const app = express();

const PORT = process.env.PORT || 3000;

const SESSION_DURATION =
    Number(process.env.SESSION_DURATION_MINUTES || 60) * 60 * 1000;

// Validate configuration
if (!process.env.JWT_SECRET ||
    process.env.JWT_SECRET.length < 32) {
    throw new Error("JWT_SECRET must be at least 32 characters");
}

if (!process.env.CLIENT_ORIGIN) {
    throw new Error("CLIENT_ORIGIN is missing");
}

// Security middleware
app.use(helmet());

app.use(cors({
    origin: process.env.CLIENT_ORIGIN
}));

app.use(express.json({
    limit: "10kb"
}));

// Session storage
// For production, replace with Redis or another shared session store.
const sessions = new Map();

// Remove expired sessions periodically
const cleanupInterval = setInterval(() => {
    const now = Date.now();

    for (const [id, session] of sessions.entries()) {
        if (session.expiresAt <= now) {
            sessions.delete(id);
        }
    }
}, 60000);

cleanupInterval.unref();

// Rate limiting
const loginLimiter = rateLimit({
    windowMs: 15 * 60 * 1000,
    limit: 10,
    standardHeaders: true,
    legacyHeaders: false,
    message: {
        error: "Too many login attempts. Try again later."
    }
});

// Generate application JWT
function generateToken(sessionId, username) {
    return jwt.sign(
        {
            sessionId,
            username
        },
        process.env.JWT_SECRET,
        {
            expiresIn: process.env.JWT_EXPIRES_IN || "1h"
        }
    );
}

// Authentication middleware
function authenticate(req, res, next) {
    const authHeader = req.headers.authorization;

    if (!authHeader || !authHeader.startsWith("Bearer ")) {
        return res.status(401).json({
            error: "Authentication required"
        });
    }

    const token = authHeader.substring(7);

    try {
        const decoded = jwt.verify(
            token,
            process.env.JWT_SECRET
        );

        const session = sessions.get(decoded.sessionId);

        if (!session || session.expiresAt <= Date.now()) {
            sessions.delete(decoded.sessionId);

            return res.status(401).json({
                error: "Session expired. Please login again."
            });
        }

        req.user = decoded;
        req.pveSession = session;

        next();

    } catch (error) {
        return res.status(401).json({
            error: "Invalid or expired token"
        });
    }
}

// Health check
app.get("/api/health", (req, res) => {
    res.json({
        status: "online",
        message: "Proxmox backend is running"
    });
});

// LOGIN
app.post(
    "/api/auth/login",
    loginLimiter,
    async (req, res) => {
        try {
            const { username, password } = req.body || {};

            if (
                typeof username !== "string" ||
                typeof password !== "string" ||
                !username.trim() ||
                !password
            ) {
                return res.status(400).json({
                    error: "Username and password are required"
                });
            }

            // Authenticate directly against Proxmox
            const pveSession = await loginUser(
                username.trim(),
                password
            );

            const sessionId = crypto.randomUUID();

            // Store Proxmox ticket on backend
            sessions.set(sessionId, {
                ticket: pveSession.ticket,
                username: pveSession.username,
                csrfToken: pveSession.CSRFPreventionToken,
                expiresAt: Date.now() + SESSION_DURATION
            });

            // Generate application token
            const token = generateToken(
                sessionId,
                pveSession.username
            );

            res.json({
                message: "Login successful",
                token,
                user: {
                    username: pveSession.username
                }
            });

        } catch (error) {
            console.error(
                "Login error:",
                error.response?.data || error.message
            );

            if (error.response?.status === 401) {
                return res.status(401).json({
                    error: "Incorrect Proxmox username or password"
                });
            }

            res.status(502).json({
                error: "Could not authenticate with Proxmox"
            });
        }
    }
);

// CURRENT USER
app.get("/api/auth/me", authenticate, (req, res) => {
    res.json({
        user: {
            username: req.pveSession.username
        }
    });
});

// GET VMS AND CONTAINERS
app.get("/api/vms", authenticate, async (req, res) => {
    try {
        const machines = await getUserVMs(
            req.pveSession.ticket
        );

        res.json({
            count: machines.length,
            machines
        });

    } catch (error) {
        console.error(
            "VM retrieval error:",
            error.response?.data || error.message
        );

        if (error.response?.status === 401) {
            return res.status(401).json({
                error: "Proxmox session expired. Please login again."
            });
        }

        res.status(502).json({
            error: "Could not retrieve Proxmox machines"
        });
    }
});

// TEST API TOKEN
// Only enabled in development mode
app.get("/api/proxmox/test", async (req, res) => {
    if (process.env.NODE_ENV !== "development") {
        return res.status(404).json({
            error: "Not found"
        });
    }

    try {
        const version = await testConnection();

        res.json({
            connected: true,
            version
        });

    } catch (error) {
        console.error(
            "Proxmox connection error:",
            error.response?.data || error.message
        );

        res.status(502).json({
            connected: false,
            error: "Proxmox API connection failed"
        });
    }
});

// LOGOUT
app.post("/api/auth/logout", authenticate, (req, res) => {
    sessions.delete(req.user.sessionId);

    res.json({
        message: "Logged out successfully"
    });
});

// 404 handler
app.use((req, res) => {
    res.status(404).json({
        error: "Endpoint not found"
    });
});

// Error handler
app.use((error, req, res, next) => {
    console.error("Server error:", error);

    res.status(500).json({
        error: "Internal server error"
    });
});

// Start server
app.listen(PORT, () => {
    console.log("--------------------------------");
    console.log(" Proxmox Backend");
    console.log("--------------------------------");
    console.log(` Server running on port ${PORT}`);
    console.log(` Environment: ${process.env.NODE_ENV}`);
    console.log("--------------------------------");
});
