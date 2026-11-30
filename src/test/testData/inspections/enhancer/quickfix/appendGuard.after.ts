import { CanActivate, Controller, ExecutionContext, UseGuards } from '@nestjs/common';

export class RolesGuard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}

@Controller()
@UseGuards(AuthGuard, RolesGuard)
export class UsersController {}

class AuthGuard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}
