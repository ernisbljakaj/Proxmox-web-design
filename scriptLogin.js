
const authForm = document.getElementById("authForm");

const title = document.getElementById("title");
const subtitle = document.getElementById("subtitle");

const nameField = document.getElementById("nameField");
const confirmField = document.getElementById("confirmField");

const submitBtn = document.getElementById("submitBtn");
const switchBtn = document.getElementById("switchBtn");
const switchText = document.getElementById("switchText");

const message = document.getElementById("message");

let isRegistering = false;

// Switch between login and register
switchBtn.addEventListener("click", () => {
    isRegistering = !isRegistering;

    message.textContent = "";

    if (isRegistering) {
        title.textContent = "Create Account";
        subtitle.textContent = "Create your account to get started.";

        nameField.style.display = "block";
        confirmField.style.display = "block";

        document.getElementById("name").required = true;
        document.getElementById("confirmPassword").required = true;

        submitBtn.textContent = "Register";
        switchText.innerHTML =
            'Already have an account? <span id="switchBtn">Login</span>';
    } else {
        title.textContent = "Login";
        subtitle.textContent = "Welcome back! Please login to your account.";

        nameField.style.display = "none";
        confirmField.style.display = "none";

        document.getElementById("name").required = false;
        document.getElementById("confirmPassword").required = false;

        submitBtn.textContent = "Login";
        switchText.innerHTML =
            'Don\'t have an account? <span id="switchBtn">Register</span>';
    }

    // Reattach switch event
    document.getElementById("switchBtn").addEventListener("click", switchMode);
});

function switchMode() {
    switchBtn.click();
}

// Get saved accounts
function getUsers() {
    return JSON.parse(localStorage.getItem("users")) || [];
}

// Handle form submission
authForm.addEventListener("submit", (e) => {
    e.preventDefault();

    const name = document.getElementById("name").value.trim();
    const email = document.getElementById("email").value.trim();
    const password = document.getElementById("password").value;
    const confirmPassword =
        document.getElementById("confirmPassword").value;

    let users = getUsers();

    message.style.color = "red";

    if (isRegistering) {

        if (password.length < 6) {
            message.textContent =
                "Password must be at least 6 characters.";
            return;
        }

        if (password !== confirmPassword) {
            message.textContent = "Passwords do not match!";
            return;
        }

        if (users.some(user => user.email === email)) {
            message.textContent = "Email already registered!";
            return;
        }

        // Create account
        users.push({
            name: name,
            email: email,
            password: password
        });

        localStorage.setItem("users", JSON.stringify(users));

        message.style.color = "green";
        message.textContent = "Account created successfully!";

        authForm.reset();

        setTimeout(() => {
            isRegistering = false;
            title.textContent = "Login";
            subtitle.textContent =
                "Welcome back! Please login to your account.";

            nameField.style.display = "none";
            confirmField.style.display = "none";

            document.getElementById("name").required = false;
            document.getElementById("confirmPassword").required = false;

            submitBtn.textContent = "Login";
            switchText.innerHTML =
                'Don\'t have an account? <span id="switchBtn">Register</span>';

            document.getElementById("switchBtn")
                .addEventListener("click", switchMode);

            message.textContent = "";
        }, 1500);

    } else {

        // Login
        const user = users.find(user =>
            user.email === email && user.password === password
        );

        if (user) {
            message.style.color = "green";
            message.textContent =
                "Login successful! Welcome " + user.name + "!";

            authForm.reset();
        } else {
            message.textContent =
                "Incorrect email or password!";
        }
    }
});
