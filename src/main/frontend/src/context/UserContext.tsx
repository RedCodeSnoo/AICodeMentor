import React, { createContext, useState, useContext } from 'react';

interface User {
  id: number;
  email: string;
  role: 'TEACHER' | 'STUDENT';
}

interface UserContextType {
  currentUser: User | null;
  login: (user: User) => void;
  logout: () => void;
  deleteCurrentAccount: () => Promise<boolean>;
}

export const UserContext = createContext<UserContextType | undefined>(undefined);

type UserProviderProps = {
  children: React.ReactNode;
}

export function UserProvider({ children }: UserProviderProps) {

  const [currentUser, setCurrentUser] = useState<User | null>(() => {
    const storedUser = sessionStorage.getItem('currentUser');
    return storedUser ? JSON.parse(storedUser) : null;
  });

  const login = (user: User) => {
    setCurrentUser(user);
    sessionStorage.setItem('currentUser', JSON.stringify(user));
  };

  const logout = () => {
    setCurrentUser(null);
    sessionStorage.removeItem('currentUser');
  };

  const deleteCurrentAccount = async () => {
    if (!currentUser) return false;

    try {
      const response = await fetch(`/api/users/${currentUser.id}`, {
        method: 'DELETE',
      });

      if (response.ok) {
        // Si la suppression en base est OK, on déconnecte localement
        logout();
        return true;
      } else {
        console.error("Erreur lors de la suppression sur le serveur");
        return false;
      }
    } catch (error) {
      console.error("Erreur réseau:", error);
      return false;
    }
  };

  const value = { currentUser, login, logout, deleteCurrentAccount };

  return (
    <UserContext.Provider value={value}>
      {children}
    </UserContext.Provider>
  );
}

export function useUser() {
  const context = useContext(UserContext);
  if (context === undefined) {
    throw new Error("useUser doit être utilisé à l'intérieur d'un UserProvider");
  }
  return context;
}