/**
 * English UI text. EVERY user-visible string lives in a file like this, never inline in components.
 * Nepali comes later as ne.ts with exactly the same keys (typed as Messages, so a missing key won't compile).
 */
const en = {
    app: {
      name: 'PharmaPlus',
    },
    login: {
      subtitle: 'Sign in to continue',
      username: 'Username',
      password: 'Password',
      submit: 'Sign in',
      usernameRequired: 'Please enter your username.',
      passwordRequired: 'Please enter your password.',
      lockoutHint: 'Repeated failed attempts lock the account for a while.',
    },
    home: {
      signedInAs: 'Signed in as {{name}}',
      logout: 'Sign out',
    },
    errors: {
      invalidCredentials: 'Incorrect username or password.',
      network: 'Cannot reach the server. Check your connection and try again.',
      accessDenied: 'You do not have permission to do this.',
      sessionExpired: 'Your session has ended. Please sign in again.',
      unexpected: 'Something went wrong. Please try again.',
      retry: 'Try again',
    },
  }
  
  export type Messages = typeof en;
  export default en