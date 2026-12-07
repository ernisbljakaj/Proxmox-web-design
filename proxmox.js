
const axios = require("axios");

const PROXMOX_URL = process.env.PROXMOX_URL;

if (!PROXMOX_URL) {
    throw new Error("PROXMOX_URL is missing from .env");
}

if (!PROXMOX_URL.startsWith("https://")) {
    throw new Error("PROXMOX_URL must use HTTPS");
}

// Shared HTTP client
const proxmoxClient = axios.create({
    baseURL: `${PROXMOX_URL}/api2/json`,
    timeout: 15000,
    headers: {
        "Content-Type": "application/x-www-form-urlencoded"
    }
});

// API token authentication
function getTokenClient() {
    const user = process.env.PROXMOX_TOKEN_USER;
    const name = process.env.PROXMOX_TOKEN_NAME;
    const secret = process.env.PROXMOX_TOKEN_SECRET;

    if (!user || !name || !secret) {
        throw new Error("Proxmox API token configuration is missing");
    }

    return axios.create({
        baseURL: `${PROXMOX_URL}/api2/json`,
        timeout: 15000,
        headers: {
            Authorization: `PVEAPIToken=${user}!${name}=${secret}`
        }
    });
}

// Login using an existing Proxmox account
async function loginUser(username, password) {
    const params = new URLSearchParams();

    params.append("username", username);
    params.append("password", password);

    const response = await proxmoxClient.post(
        "/access/ticket",
        params
    );

    return response.data.data;
}

// Retrieve VMs and LXC containers
async function getUserVMs(ticket) {
    const response = await proxmoxClient.get(
        "/cluster/resources",
        {
            params: {
                type: "vm"
            },
            headers: {
                Cookie: `PVEAuthCookie=${ticket}`
            }
        }
    );

    return response.data.data;
}

// Test API token connection
async function testConnection() {
    const client = getTokenClient();

    const response = await client.get("/version");

    return response.data.data;
}

module.exports = {
    loginUser,
    getUserVMs,
    testConnection
};
